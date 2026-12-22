package com.doculab.notification_service.integration;

import com.doculab.notification_service.support.TestcontainersConfiguration;
import com.doculab.events.EventTypes;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static com.doculab.notification_service.support.TestEvents.data;
import static com.doculab.notification_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;

/** The real listener against a real broker: delivery, and malformed messages going to the DLT. */
@SpringBootTest(properties = {
        "doculab.notifications.events-enabled=true",
        "doculab.notifications.retry-attempts=1",
        "doculab.notifications.retry-initial-interval=PT0.1S",
        "spring.kafka.security.protocol=PLAINTEXT"
})
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, KafkaEventsIT.Broker.class})
@ExtendWith(OutputCaptureExtension.class)
class KafkaEventsIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {
        @Bean
        @ServiceConnection
        KafkaContainer kafka() {
            return new KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0"));
        }
    }

    @Autowired KafkaContainer kafka;
    @Autowired KafkaTemplate<String, String> template;
    @Autowired JdbcTemplate jdbc;

    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();


    static void await(BooleanSupplier condition) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (!condition.getAsBoolean() && Instant.now().isBefore(deadline)) {
            Thread.sleep(200);
        }
        assertThat(condition.getAsBoolean()).as("condition within 30s").isTrue();
    }

    @Test
    void consumesEventsAndDeadLettersMalformedOnesWithoutLoggingThem(CapturedOutput output) throws Exception {
        // The test broker auto-creates the source topics; the DLT is created by the service itself.
        template.send(EventTypes.USER_REGISTERED, alice.toString(), event(EventTypes.USER_REGISTERED, alice,
                data("userId", alice, "username", "alice", "email", "alice@example.com")));
        template.send(EventTypes.DOCUMENT_CREATED, doc.toString(), event(EventTypes.DOCUMENT_CREATED, alice,
                data("documentId", doc, "ownerId", alice, "title", "Plan")));
        template.send(EventTypes.DOCUMENT_SHARED, doc.toString(), event(EventTypes.DOCUMENT_SHARED, alice,
                data("documentId", doc, "userId", bob, "access", "EDITOR", "title", "Plan")));
        String malformed = "{\"not\":\"an envelope\",\"secret\":\"payload-must-not-be-logged\"}";
        template.send(EventTypes.DOCUMENT_SHARED, doc.toString(), malformed);

        await(() -> jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Long.class, bob) == 1);
        assertThat(jdbc.queryForObject("SELECT type FROM notifications WHERE recipient_id = ?", String.class, bob))
                .isEqualTo("DOCUMENT_SHARED");

        try (Consumer<String, String> dlt = new DefaultKafkaConsumerFactory<>(Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-check",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            dlt.subscribe(List.of(EventTypes.DOCUMENT_SHARED + EventTypes.DEAD_LETTER_SUFFIX));
            Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
            String found = null;
            while (found == null && Instant.now().isBefore(deadline)) {
                ConsumerRecords<String, String> records = dlt.poll(Duration.ofMillis(500));
                for (var r : records) {
                    found = r.value();
                }
            }
            assertThat(found).isEqualTo(malformed);
        }
        assertThat(output.getAll()).doesNotContain("payload-must-not-be-logged");
    }
}
