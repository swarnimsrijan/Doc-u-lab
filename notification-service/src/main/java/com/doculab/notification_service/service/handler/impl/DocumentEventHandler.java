package com.doculab.notification_service.service.handler.impl;

import com.doculab.notification_service.dao.DocumentAccessDao;
import com.doculab.notification_service.dto.event.DocumentAccessRevokedPayload;
import com.doculab.notification_service.dto.event.DocumentCreatedPayload;
import com.doculab.notification_service.dto.event.DocumentDeletedPayload;
import com.doculab.notification_service.dto.event.DocumentSharedPayload;
import com.doculab.notification_service.dto.event.DocumentUpdatedPayload;
import com.doculab.notification_service.service.NotificationFactory;
import com.doculab.notification_service.service.NotificationService;
import com.doculab.notification_service.service.handler.EventHandler;
import com.doculab.events.EventEnvelope;
import com.doculab.events.EventTypes;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Keeps the copy of document access current, and tells people when a document is shared with
 * them (or their role on it changes).
 */
@Component
@RequiredArgsConstructor
public class DocumentEventHandler implements EventHandler {

    private final DocumentAccessDao access;
    private final NotificationService notifications;
    private final NotificationFactory factory;
    private final ObjectMapper json;

    @Override
    public Set<String> topics() {
        return Set.of(EventTypes.DOCUMENT_CREATED, EventTypes.DOCUMENT_UPDATED, EventTypes.DOCUMENT_SHARED,
                EventTypes.DOCUMENT_ACCESS_REVOKED, EventTypes.DOCUMENT_DELETED);
    }

    @Override
    public void handle(EventEnvelope event) {
        switch (event.type()) {
            case EventTypes.DOCUMENT_CREATED -> {
                DocumentCreatedPayload d = event.dataAs(json, DocumentCreatedPayload.class);
                access.saveDocument(d.documentId(), d.ownerId(), d.title(), event.occurredAt());
            }
            case EventTypes.DOCUMENT_UPDATED -> {
                DocumentUpdatedPayload d = event.dataAs(json, DocumentUpdatedPayload.class);
                access.rename(d.documentId(), d.title(), event.occurredAt());
            }
            case EventTypes.DOCUMENT_SHARED -> shared(event, event.dataAs(json, DocumentSharedPayload.class));
            case EventTypes.DOCUMENT_ACCESS_REVOKED -> {
                DocumentAccessRevokedPayload d = event.dataAs(json, DocumentAccessRevokedPayload.class);
                access.revoke(d.documentId(), d.userId());
            }
            case EventTypes.DOCUMENT_DELETED ->
                    access.deleteDocument(event.dataAs(json, DocumentDeletedPayload.class).documentId());
            default -> throw new IllegalArgumentException("not a document topic: " + event.type());
        }
    }

    private void shared(EventEnvelope event, DocumentSharedPayload share) {
        access.grant(share.documentId(), share.userId(), share.access(), event.occurredAt());
        if (share.userId().equals(event.actorId())) {
            return;
        }
        notifications.record(factory.documentShared(event.eventId(), share.userId(), event.actorId(),
                share.documentId(), share.title()));
    }
}
