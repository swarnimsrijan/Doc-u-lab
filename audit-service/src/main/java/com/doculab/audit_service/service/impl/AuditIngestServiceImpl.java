package com.doculab.audit_service.service.impl;

import com.doculab.audit_service.dao.AuditEventDao;
import com.doculab.audit_service.model.AuditEvent;
import com.doculab.audit_service.service.AuditIngestService;
import com.doculab.audit_service.service.redaction.EventDataRedactor;
import com.doculab.events.EventEnvelope;
import com.doculab.events.MalformedEventException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Unlike notification-service, this doesn't interpret the data: any version of any event is
 * kept, so the trail doesn't lose history when a producer moves to a new version.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditIngestServiceImpl implements AuditIngestService {

    private final AuditEventDao dao;
    private final EventDataRedactor redactor;
    private final ObjectMapper json;
    private final Clock clock;

    @Override
    @Transactional
    public void ingest(String topic, String payload) {
        EventEnvelope event = parse(payload);
        if (!topic.equals(event.type())) {
            throw new MalformedEventException("event " + event.eventId() + " has type " + event.type() + " on " + topic);
        }
        if (event.version() < 1) {
            throw new MalformedEventException("event " + event.eventId() + " has invalid version " + event.version());
        }
        if (!event.data().isObject()) {
            throw new MalformedEventException("event " + event.eventId() + " has non-object data");
        }
        AuditEvent row = AuditEvent.builder()
                .eventId(event.eventId())
                .type(event.type())
                .version(event.version())
                .occurredAt(event.occurredAt())
                .recordedAt(clock.instant())
                .actorId(event.actorId())
                .documentId(uuid(event, "documentId"))
                .userId(uuid(event, "userId"))
                .data(redactor.redact(event.type(), event.data()))
                .build();
        if (!dao.append(row)) {
            log.debug("Skipping redelivered event {}", event.eventId());
        }
    }

    private static UUID uuid(EventEnvelope event, String field) {
        JsonNode value = event.data().get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            return UUID.fromString(value.asText());
        } catch (IllegalArgumentException e) {
            throw new MalformedEventException("event " + event.eventId() + " has an invalid " + field);
        }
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
