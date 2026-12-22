package com.doculab.events;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Something a service wants to announce, before it gets an id and a timestamp. Build it with
 * {@link #builder()}; the outbox turns it into an {@link EventEnvelope}.
 *
 * @param topic   the Kafka topic, which is also the event type (e.g. {@code document.shared})
 * @param key     the record key; events with the same key stay in order (use the document id)
 * @param actorId who caused it, or null for system events
 * @param version the {@code data} schema version (see KafkaTopics.md)
 * @param data    the payload; serialised to JSON
 */
public record DomainEvent(String topic, String key, UUID actorId, int version, Object data) {

    private static final Pattern TOPIC = Pattern.compile("[a-z][a-z0-9]*(\\.[a-z][a-z0-9]*)+");

    public DomainEvent {
        Objects.requireNonNull(topic, "topic");
        if (!TOPIC.matcher(topic).matches()) {
            throw new IllegalArgumentException("topic must look like 'area.event', got: " + topic);
        }
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("key is required");
        }
        if (version < 1) {
            throw new IllegalArgumentException("version must be >= 1");
        }
        Objects.requireNonNull(data, "data");
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String topic;
        private String key;
        private UUID actorId;
        private int version = 1;
        private Object data;

        private Builder() {
        }

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder key(String key) {
            this.key = key;
            return this;
        }

        public Builder key(UUID key) {
            this.key = key == null ? null : key.toString();
            return this;
        }

        public Builder actorId(UUID actorId) {
            this.actorId = actorId;
            return this;
        }

        public Builder version(int version) {
            this.version = version;
            return this;
        }

        public Builder data(Object data) {
            this.data = data;
            return this;
        }

        public DomainEvent build() {
            return new DomainEvent(topic, key, actorId, version, data);
        }
    }
}
