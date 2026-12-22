package com.doculab.notification_service.service.handler;

import com.doculab.events.EventEnvelope;

import java.util.Set;

/**
 * Handles the events of some topics (strategy). Runs inside the ingest transaction, after the
 * event has been checked and recorded as processed, so it is called once per event.
 */
public interface EventHandler {

    Set<String> topics();

    void handle(EventEnvelope event);
}
