package com.doculab.audit_service.integration;

import com.doculab.audit_service.config.KafkaConsumerConfig;
import com.doculab.audit_service.support.TestcontainersConfiguration;
import com.doculab.events.EventTypes;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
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

import static com.doculab.audit_service.support.TestEvents.data;
import static com.doculab.audit_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;

/** The real listener against a real broker: every topic recorded, malformed messages parked on the DLT. */
@SpringBootTest(properties = {
        "doculab.audit.events-enabled=true",
        "doculab.audit.retry-attempts=1",
        "doculab.audit.retry-initial-interval=PT0.1S",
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

    static void await(BooleanSupplier condition) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (!condition.getAsBoolean() && Instant.now().isBefore(deadline)) {
            Thread.sleep(200);
        }
        assertThat(condition.getAsBoolean()).as("condition within 30s").isTrue();
    }

    @Test
    void recordsEveryTopicAndDeadLettersMalformedMessagesWithoutLoggingThem(CapturedOutput output) throws Exception {
        UUID actor = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        for (String topic : KafkaConsumerConfig.TOPICS) {
            template.send(topic, subject.toString(), event(topic, actor,
                    data("userId", subject, "documentId", subject, "email", "who@example.com")));
        }
        String malformed = "{\"not\":\"an envelope\",\"secret\":\"payload-must-not-be-logged\"}";
        template.send(EventTypes.DOCUMENT_SHARED, subject.toString(), malformed);

        await(() -> jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE actor_id = ?", Long.class, actor)
                == KafkaConsumerConfig.TOPICS.size());
        assertThat(jdbc.queryForList("SELECT type FROM audit_events WHERE actor_id = ?", String.class, actor))
                .containsExactlyInAnyOrderElementsOf(KafkaConsumerConfig.TOPICS);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE data::text LIKE '%example.com%'", Long.class))
                .isZero();

        try (Consumer<String, String> dlt = new DefaultKafkaConsumerFactory<>(Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-check",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            dlt.subscribe(List.of(KafkaConsumerConfig.DEAD_LETTER_TOPIC));
            Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
            String found = null;
            while (found == null && Instant.now().isBefore(deadline)) {
                for (var r : dlt.poll(Duration.ofMillis(500))) {
                    found = r.value();
                }
            }
            assertThat(found).isEqualTo(malformed);
        }
        assertThat(output.getAll()).doesNotContain("payload-must-not-be-logged").doesNotContain("who@example.com");
    }
}
