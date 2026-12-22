package com.doculab.events.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Moves events from the outbox to Kafka, oldest first. On the first failure it stops the batch
 * (so events with the same key never overtake each other), records the error and backs off
 * exponentially up to {@code maxBackoff}. Published rows are deleted after {@code retention}.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** Hooks for metrics; no-ops by default. */
    public interface Listener {
        default void published(String topic) {
        }

        default void failed(String topic) {
        }

        Listener NONE = new Listener() {
        };
    }

    private final OutboxStore store;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int batchSize;
    private final Duration sendTimeout;
    private final Duration maxBackoff;
    private final Duration retention;
    private final Listener listener;

    private int consecutiveFailures;
    private Instant nextAttempt = Instant.MIN;
    private Instant nextPurge = Instant.MIN;

    private OutboxRelay(Builder b) {
        this.store = b.store;
        this.kafka = b.kafka;
        this.tx = b.tx;
        this.clock = b.clock;
        this.batchSize = b.batchSize;
        this.sendTimeout = b.sendTimeout;
        this.maxBackoff = b.maxBackoff;
        this.retention = b.retention;
        this.listener = b.listener;
    }

    /** One polling round; returns how many events were published. Called on a fixed delay. */
    public synchronized int relayOnce() {
        Instant now = clock.instant();
        if (now.isBefore(nextAttempt)) {
            return 0;
        }
        int published = publishBatch();
        purgeIfDue(now);
        return published;
    }

    /** How one batch went: how many were sent, and whether it stopped on a failure. */
    private record BatchResult(int sent, boolean stopped) {
        static final BatchResult EMPTY = new BatchResult(0, false);
    }

    private int publishBatch() {
        BatchResult result = tx.execute(status -> {
            List<OutboxRecord> batch = store.lockNextBatch(batchSize);
            int sent = 0;
            for (OutboxRecord record : batch) {
                try {
                    kafka.send(new ProducerRecord<>(record.topic(), record.key(), record.payload()))
                            .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
                    store.markPublished(record.eventId(), clock.instant());
                    listener.published(record.topic());
                    sent++;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    onFailure(record, e);
                    return new BatchResult(sent, true);
                } catch (ExecutionException | TimeoutException | RuntimeException e) {
                    onFailure(record, e);
                    return new BatchResult(sent, true);
                }
            }
            return new BatchResult(sent, false);
        });
        if (result == null) {
            result = BatchResult.EMPTY;
        }
        if (result.stopped()) {
            backOff();
        } else {
            consecutiveFailures = 0;
            nextAttempt = Instant.MIN;
        }
        return result.sent();
    }

    private void onFailure(OutboxRecord record, Exception e) {
        Throwable cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
        // Only the exception type and message: never the payload.
        String error = cause.getClass().getSimpleName() + ": " + cause.getMessage();
        store.markFailed(record.eventId(), error);
        listener.failed(record.topic());
        log.warn("Could not publish event {} to {} (attempt {}): {}",
                record.eventId(), record.topic(), record.attempts() + 1, error);
    }

    private void backOff() {
        consecutiveFailures++;
        long seconds = 1L << Math.min(consecutiveFailures - 1, 20);
        Duration delay = Duration.ofSeconds(seconds);
        if (delay.compareTo(maxBackoff) > 0) {
            delay = maxBackoff;
        }
        nextAttempt = clock.instant().plus(delay);
    }

    private void purgeIfDue(Instant now) {
        if (now.isBefore(nextPurge)) {
            return;
        }
        nextPurge = now.plus(Duration.ofHours(1));
        Integer purged = tx.execute(status -> store.purgePublishedBefore(now.minus(retention)));
        if (purged != null && purged > 0) {
            log.info("Purged {} published outbox events older than {}", purged, retention);
        }
    }

    /** For tests and metrics. */
    Instant nextAttempt() {
        return nextAttempt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private OutboxStore store;
        private KafkaTemplate<String, String> kafka;
        private TransactionTemplate tx;
        private Clock clock = Clock.systemUTC();
        private int batchSize = 100;
        private Duration sendTimeout = Duration.ofSeconds(10);
        private Duration maxBackoff = Duration.ofMinutes(1);
        private Duration retention = Duration.ofDays(7);
        private Listener listener = Listener.NONE;

        private Builder() {
        }

        public Builder store(OutboxStore store) {
            this.store = store;
            return this;
        }

        public Builder kafka(KafkaTemplate<String, String> kafka) {
            this.kafka = kafka;
            return this;
        }

        public Builder transactions(TransactionTemplate tx) {
            this.tx = tx;
            return this;
        }

        public Builder clock(Clock clock) {
            this.clock = clock;
            return this;
        }

        public Builder batchSize(int batchSize) {
            this.batchSize = batchSize;
            return this;
        }

        public Builder sendTimeout(Duration sendTimeout) {
            this.sendTimeout = sendTimeout;
            return this;
        }

        public Builder maxBackoff(Duration maxBackoff) {
            this.maxBackoff = maxBackoff;
            return this;
        }

        public Builder retention(Duration retention) {
            this.retention = retention;
            return this;
        }

        public Builder listener(Listener listener) {
            this.listener = listener;
            return this;
        }

        public OutboxRelay build() {
            if (store == null || kafka == null || tx == null) {
                throw new IllegalStateException("store, kafka and transactions are required");
            }
            if (batchSize < 1) {
                throw new IllegalStateException("batchSize must be >= 1");
            }
            return new OutboxRelay(this);
        }
    }
}
