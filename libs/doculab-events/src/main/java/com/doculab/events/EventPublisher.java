package com.doculab.events;

import java.util.UUID;

/**
 * Announces a domain event. The implementation is the transactional outbox, so this must be
 * called inside the transaction that makes the change: the event is stored with the change and
 * published to Kafka afterwards, or not at all if the transaction rolls back.
 */
public interface EventPublisher {

    /** Stores the event for publishing and returns its {@code eventId}. */
    UUID publish(DomainEvent event);
}
