package com.doculab.notification_service.service;

/** Turns one Kafka message into read-model updates and notifications. */
public interface EventIngestService {

    /**
     * Handles the message in one transaction: an event already processed is skipped, and a message
     * that can never be processed throws {@link com.doculab.events.MalformedEventException}.
     */
    void ingest(String topic, String payload);
}
