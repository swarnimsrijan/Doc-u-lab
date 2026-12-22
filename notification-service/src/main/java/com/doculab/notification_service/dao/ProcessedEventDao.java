package com.doculab.notification_service.dao;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventDao {

    /** Records the event; false if it was already processed (a redelivery). */
    boolean markProcessed(UUID eventId, String topic, Instant at);

    int purgeBefore(Instant before);
}
