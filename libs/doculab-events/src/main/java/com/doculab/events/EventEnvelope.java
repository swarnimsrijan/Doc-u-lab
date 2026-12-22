package com.doculab.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * The JSON shape of every Doc-u-lab event on Kafka (the contract is in KafkaTopics.md).
 * Unknown fields are ignored, so producers can add fields without breaking consumers.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventEnvelope(UUID eventId, String type, int version, Instant occurredAt, UUID actorId, JsonNode data) {

    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(data, "data");
    }

    /** Reads {@code data} as one of the consumer's own payload types. */
    public <T> T dataAs(ObjectMapper mapper, Class<T> type) {
        try {
            return mapper.treeToValue(data, type);
        } catch (Exception e) {
            throw new MalformedEventException("event " + eventId + " (" + this.type + ") has unreadable data", e);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private UUID eventId;
        private String type;
        private int version = 1;
        private Instant occurredAt;
        private UUID actorId;
        private JsonNode data;

        private Builder() {
        }

        public Builder eventId(UUID eventId) {
            this.eventId = eventId;
            return this;
        }

        public Builder type(String type) {
            this.type = type;
            return this;
        }

        public Builder version(int version) {
            this.version = version;
            return this;
        }

        public Builder occurredAt(Instant occurredAt) {
            this.occurredAt = occurredAt;
            return this;
        }

        public Builder actorId(UUID actorId) {
            this.actorId = actorId;
            return this;
        }

        public Builder data(JsonNode data) {
            this.data = data;
            return this;
        }

        public EventEnvelope build() {
            return new EventEnvelope(eventId, type, version, occurredAt, actorId, data);
        }
    }
}
