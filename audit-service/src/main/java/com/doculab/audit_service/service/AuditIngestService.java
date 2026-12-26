package com.doculab.audit_service.service;

/** Records one message from Kafka in the trail. */
public interface AuditIngestService {

    /**
     * Stores the event once; redeliveries are ignored.
     *
     * @throws com.doculab.events.MalformedEventException if it can never be stored (sent to the DLT)
     */
    void ingest(String topic, String payload);
}
