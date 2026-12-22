package com.doculab.notification_service.service.handler.impl;

import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.dto.event.UserPayload;
import com.doculab.notification_service.service.handler.EventHandler;
import com.doculab.events.EventEnvelope;
import com.doculab.events.EventTypes;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Keeps the user directory current. Both topics carry the user's current name and email. */
@Component
@RequiredArgsConstructor
public class UserEventHandler implements EventHandler {

    private final UserDirectoryDao directory;
    private final ObjectMapper json;

    @Override
    public Set<String> topics() {
        return Set.of(EventTypes.USER_REGISTERED, EventTypes.USER_UPDATED);
    }

    @Override
    public void handle(EventEnvelope event) {
        UserPayload user = event.dataAs(json, UserPayload.class);
        directory.save(user.userId(), user.username(), user.email(), event.occurredAt());
    }
}
