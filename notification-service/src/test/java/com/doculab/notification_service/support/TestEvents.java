package com.doculab.notification_service.support;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Builds event messages shaped like the producers' (envelope + data), as JSON strings. */
public final class TestEvents {

    private static final ObjectMapper JSON = new ObjectMapper();

    private TestEvents() {}

    public static String event(String type, UUID actorId, Map<String, ?> data) {
        return event(UUID.randomUUID(), type, actorId, data);
    }

    public static String event(UUID eventId, String type, UUID actorId, Map<String, ?> data) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId.toString());
        envelope.put("type", type);
        envelope.put("version", 1);
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("actorId", actorId == null ? null : actorId.toString());
        envelope.put("data", data);
        try {
            return JSON.writeValueAsString(envelope);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A map that allows null values (Map.of doesn't). */
    public static Map<String, Object> data(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            map.put((String) keyValues[i], value instanceof UUID u ? u.toString() : value);
        }
        return map;
    }
}
