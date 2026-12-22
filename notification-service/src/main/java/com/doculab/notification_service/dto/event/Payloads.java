package com.doculab.notification_service.dto.event;

import com.doculab.events.MalformedEventException;

/** Checks for payload records; a missing field makes the event unprocessable (it goes to the DLT). */
final class Payloads {

    private Payloads() {}

    static <T> T required(T value, String field) {
        if (value == null || (value instanceof String s && s.isBlank())) {
            throw new MalformedEventException("missing " + field);
        }
        return value;
    }
}
