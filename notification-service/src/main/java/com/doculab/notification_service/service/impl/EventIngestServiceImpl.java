package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.dao.ProcessedEventDao;
import com.doculab.notification_service.service.EventIngestService;
import com.doculab.notification_service.service.handler.EventHandler;
import com.doculab.events.EventEnvelope;
import com.doculab.events.MalformedEventException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class EventIngestServiceImpl implements EventIngestService {

    /** The envelope version this service understands. A newer one is a breaking change. */
    static final int SUPPORTED_VERSION = 1;

    private final Map<String, EventHandler> handlers = new HashMap<>();
    private final ProcessedEventDao processed;
    private final ObjectMapper json;
    private final Clock clock;

    public EventIngestServiceImpl(List<EventHandler> handlers, ProcessedEventDao processed, ObjectMapper json,
                                  Clock clock) {
        for (EventHandler handler : handlers) {
            for (String topic : handler.topics()) {
                if (this.handlers.putIfAbsent(topic, handler) != null) {
                    throw new IllegalStateException("two handlers for " + topic);
                }
            }
        }
        this.processed = processed;
        this.json = json;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void ingest(String topic, String payload) {
        EventHandler handler = handlers.get(topic);
        if (handler == null) {
            throw new MalformedEventException("no handler for topic " + topic);
        }
        EventEnvelope event = parse(payload);
        if (!topic.equals(event.type())) {
            throw new MalformedEventException("event " + event.eventId() + " has type " + event.type() + " on " + topic);
        }
        if (event.version() != SUPPORTED_VERSION) {
            throw new MalformedEventException("event " + event.eventId() + " has unsupported version " + event.version());
        }
        if (!processed.markProcessed(event.eventId(), topic, clock.instant())) {
            log.debug("Skipping redelivered event {}", event.eventId());
            return;
        }
        handler.handle(event);
    }

    /** Never logs or rethrows the payload itself: it can hold names, emails and comment text. */
    private EventEnvelope parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new MalformedEventException("empty message");
        }
        try {
            return json.readValue(payload, EventEnvelope.class);
        } catch (JsonProcessingException e) {
            throw new MalformedEventException("unreadable envelope (" + e.getClass().getSimpleName() + ")");
        }
    }
}
