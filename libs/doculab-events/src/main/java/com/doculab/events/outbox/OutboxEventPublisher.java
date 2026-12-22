package com.doculab.events.outbox;

import com.doculab.events.DomainEvent;
import com.doculab.events.EventEnvelope;
import com.doculab.events.EventPublisher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.UUID;

/**
 * Writes events to the outbox table in the caller's transaction. Refuses to run outside one:
 * an event stored without its change (or a change without its event) is exactly what the outbox
 * exists to prevent.
 */
public class OutboxEventPublisher implements EventPublisher {

    private final OutboxStore store;
    private final ObjectMapper mapper;
    private final Clock clock;

    public OutboxEventPublisher(OutboxStore store, ObjectMapper mapper, Clock clock) {
        this.store = store;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public UUID publish(DomainEvent event) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalTransactionStateException(
                    "EventPublisher.publish must run inside the read-write transaction that makes the change");
        }
        EventEnvelope envelope = EventEnvelope.builder()
                .eventId(UUID.randomUUID())
                .type(event.topic())
                .version(event.version())
                .occurredAt(clock.instant())
                .actorId(event.actorId())
                .data(mapper.valueToTree(event.data()))
                .build();
        store.append(OutboxRecord.builder()
                .eventId(envelope.eventId())
                .topic(event.topic())
                .key(event.key())
                .payload(serialise(envelope))
                .createdAt(envelope.occurredAt())
                .build());
        return envelope.eventId();
    }

    private String serialise(EventEnvelope envelope) {
        try {
            return mapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("event data can't be written as JSON: " + envelope.type(), e);
        }
    }
}
