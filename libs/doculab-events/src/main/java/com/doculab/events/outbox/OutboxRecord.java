package com.doculab.events.outbox;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code outbox_events}: a serialised envelope waiting to be (or already) published. */
public record OutboxRecord(UUID eventId, String topic, String key, String payload, Instant createdAt, int attempts) {

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private UUID eventId;
        private String topic;
        private String key;
        private String payload;
        private Instant createdAt;
        private int attempts;

        private Builder() {
        }

        public Builder eventId(UUID eventId) {
            this.eventId = eventId;
            return this;
        }

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder key(String key) {
            this.key = key;
            return this;
        }

        public Builder payload(String payload) {
            this.payload = payload;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder attempts(int attempts) {
            this.attempts = attempts;
            return this;
        }

        public OutboxRecord build() {
            return new OutboxRecord(eventId, topic, key, payload, createdAt, attempts);
        }
    }
}
