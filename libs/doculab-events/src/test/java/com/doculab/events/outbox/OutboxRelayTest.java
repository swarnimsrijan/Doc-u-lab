package com.doculab.events.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxRelayTest {

    /** In-memory store that behaves like the table. */
    static class FakeStore implements OutboxStore {
        final Map<UUID, OutboxRecord> pending = new LinkedHashMap<>();
        final List<UUID> published = new ArrayList<>();
        final Map<UUID, String> errors = new LinkedHashMap<>();

        void add(String topic, String payload) {
            UUID id = UUID.randomUUID();
            pending.put(id, OutboxRecord.builder().eventId(id).topic(topic).key("k").payload(payload)
                    .createdAt(Instant.EPOCH).build());
        }

        @Override public void append(OutboxRecord r) { pending.put(r.eventId(), r); }
        @Override public List<OutboxRecord> lockNextBatch(int limit) { return pending.values().stream().limit(limit).toList(); }
        @Override public void markPublished(UUID id, Instant at) { pending.remove(id); published.add(id); }
        @Override public void markFailed(UUID id, String error) { errors.put(id, error); }
        @Override public int purgePublishedBefore(Instant cutoff) { return 0; }
        @Override public long countPending() { return pending.size(); }
    }

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-22T10:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    FakeStore store;
    MutableClock clock;
    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    List<String> sentPayloads = new ArrayList<>();
    boolean kafkaDown;
    OutboxRelay relay;

    @BeforeEach
    void setUp() {
        store = new FakeStore();
        clock = new MutableClock();
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(kafka.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            ProducerRecord<String, String> record = inv.getArgument(0);
            if (kafkaDown) {
                return CompletableFuture.failedFuture(new IllegalStateException("broker unavailable"));
            }
            sentPayloads.add(record.value());
            return CompletableFuture.completedFuture(new SendResult<>(record, null));
        });
        relay = OutboxRelay.builder().store(store).kafka(kafka).transactions(new TransactionTemplate(tx))
                .clock(clock).batchSize(10).maxBackoff(Duration.ofSeconds(4)).build();
    }

    @Test
    void publishesOldestFirstAndMarksThem() {
        store.add("a.one", "p1");
        store.add("a.two", "p2");
        assertThat(relay.relayOnce()).isEqualTo(2);
        assertThat(sentPayloads).containsExactly("p1", "p2");
        assertThat(store.pending).isEmpty();
    }

    @Test
    void stopsAtTheFirstFailureAndBacksOffExponentially() {
        store.add("a.one", "secret-payload");
        store.add("a.two", "p2");
        kafkaDown = true;

        assertThat(relay.relayOnce()).isZero();
        assertThat(store.errors).hasSize(1);
        String error = store.errors.values().iterator().next();
        assertThat(error).contains("broker unavailable").doesNotContain("secret-payload");
        assertThat(relay.nextAttempt()).isEqualTo(clock.now.plusSeconds(1));

        // During the back-off nothing is tried.
        assertThat(relay.relayOnce()).isZero();
        assertThat(store.errors).hasSize(1);

        clock.now = clock.now.plusSeconds(1);
        relay.relayOnce();
        assertThat(relay.nextAttempt()).isEqualTo(clock.now.plusSeconds(2));
        clock.now = clock.now.plusSeconds(2);
        relay.relayOnce();
        clock.now = clock.now.plusSeconds(4);
        relay.relayOnce();
        // Capped at maxBackoff (4 s), not 8 s.
        assertThat(relay.nextAttempt()).isEqualTo(clock.now.plusSeconds(4));

        kafkaDown = false;
        clock.now = clock.now.plusSeconds(4);
        assertThat(relay.relayOnce()).isEqualTo(2);
        assertThat(sentPayloads).containsExactly("secret-payload", "p2");
        assertThat(relay.nextAttempt()).isEqualTo(Instant.MIN);
    }

    @Test
    void truncatesLongErrors() {
        assertThat(JdbcOutboxStore.truncate("x".repeat(900))).hasSize(JdbcOutboxStore.MAX_ERROR_LENGTH);
        assertThat(JdbcOutboxStore.truncate(null)).isNull();
    }
}
