package com.doculab.audit_service.service.redaction;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/** Decides what of an event's data is kept in the trail. */
public interface EventDataRedactor {

    /** @return a copy of {@code data} safe to store; the input is not changed */
    Map<String, Object> redact(String type, JsonNode data);
}
