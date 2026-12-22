package com.doculab.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:doculab-events/outbox.sql",
        "doculab.events.enabled=true",
        "doculab.events.owned-topics=test.happened",
        "doculab.events.poll-interval=100ms",
})
class OutboxIT {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class App {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>(DockerImageName.parse("postgres:17-alpine"));
        }

        @Bean
        @ServiceConnection
        KafkaContainer kafka() {
            return new KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0"));
        }
    }

    record Happened(UUID thingId, String note) {
    }

    @Autowired EventPublisher events;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;

    final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM outbox_events");
    }

    DomainEvent event(UUID thing) {
        return DomainEvent.builder().topic("test.happened").key(thing).actorId(thing)
                .data(new Happened(thing, "hello")).build();
    }

    @Test
    void refusesToPublishOutsideATransaction() {
        assertThatThrownBy(() -> events.publish(event(UUID.randomUUID())))
                .isInstanceOf(IllegalTransactionStateException.class);
        tx.setReadOnly(true);
        try {
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> events.publish(event(UUID.randomUUID()))))
                    .isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            tx.setReadOnly(false);
        }
    }

    @Test
    void rolledBackChangesLeaveNoEvent() {
        tx.executeWithoutResult(status -> {
            events.publish(event(UUID.randomUUID()));
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events", Long.class)).isZero();
    }

    @Test
    void committedEventsReachKafkaWithTheEnvelope() throws Exception {
        UUID thing = UUID.randomUUID();
        UUID eventId = tx.execute(status -> events.publish(event(thing)));

        List<ConsumerRecord<String, String>> received = consume("test.happened", Duration.ofSeconds(20), eventId.toString());
        ConsumerRecord<String, String> record = received.stream()
                .filter(r -> r.value().contains(eventId.toString())).findFirst().orElseThrow();
        assertThat(record.key()).isEqualTo(thing.toString());

        EventEnvelope envelope = mapper.readValue(record.value(), EventEnvelope.class);
        assertThat(envelope.eventId()).isEqualTo(eventId);
        assertThat(envelope.type()).isEqualTo("test.happened");
        assertThat(envelope.version()).isEqualTo(1);
        assertThat(envelope.actorId()).isEqualTo(thing);
        assertThat(envelope.occurredAt()).isBefore(Instant.now().plusSeconds(1));
        assertThat(envelope.dataAs(mapper, Happened.class)).isEqualTo(new Happened(thing, "hello"));
        // Timestamps are ISO strings, not numbers.
        assertThat(record.value()).containsPattern("\"occurredAt\":\"\\d{4}-\\d{2}-\\d{2}T");

        assertThat(jdbc.queryForObject("SELECT published_at IS NOT NULL FROM outbox_events WHERE event_id = ?",
                Boolean.class, eventId)).isTrue();
    }

    @Test
    void createsOwnedTopicsWithThreePartitions() throws Exception {
        try (AdminClient admin = AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
            var description = admin.describeTopics(List.of("test.happened")).allTopicNames().get().get("test.happened");
            assertThat(description.partitions()).hasSize(3);
        }
    }

    private List<ConsumerRecord<String, String>> consume(String topic, Duration timeout, String until) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, String>> all = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            long end = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < end) {
                consumer.poll(Duration.ofMillis(500)).forEach(all::add);
                if (all.stream().anyMatch(r -> r.value().contains(until))) {
                    break;
                }
            }
        }
        return all;
    }
}
