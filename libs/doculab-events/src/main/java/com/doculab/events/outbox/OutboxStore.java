package com.doculab.events.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Data access for the {@code outbox_events} table (DDL: {@code doculab-events/outbox.sql}). */
public interface OutboxStore {

    void append(OutboxRecord record);

    /**
     * The oldest unpublished events, locked for this transaction ({@code FOR UPDATE SKIP LOCKED}),
     * so two instances of a service never publish the same rows at the same time.
     */
    List<OutboxRecord> lockNextBatch(int limit);

    void markPublished(UUID eventId, Instant publishedAt);

    void markFailed(UUID eventId, String error);

    /** Deletes published events older than {@code cutoff}; returns how many. */
    int purgePublishedBefore(Instant cutoff);

    long countPending();
}
