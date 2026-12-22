package com.doculab.document_service.service.impl;

import com.doculab.document_service.dto.events.DocumentAccessRevokedEvent;
import com.doculab.document_service.dto.events.DocumentCreatedEvent;
import com.doculab.document_service.dto.events.DocumentDeletedEvent;
import com.doculab.document_service.dto.events.DocumentSharedEvent;
import com.doculab.document_service.dto.events.DocumentUpdatedEvent;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.service.DocumentEventService;
import com.doculab.events.DomainEvent;
import com.doculab.events.EventPublisher;
import com.doculab.events.EventTypes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Builds the payloads and hands them to the outbox. Every event is keyed by the document id. */
@Service
@RequiredArgsConstructor
public class DocumentEventServiceImpl implements DocumentEventService {

    private final EventPublisher events;

    @Override
    public void created(Document document, UUID actorId) {
        publish(EventTypes.DOCUMENT_CREATED, document.getDocumentId(), actorId, DocumentCreatedEvent.builder()
                .documentId(document.getDocumentId())
                .ownerId(document.getOwnerId())
                .title(document.getTitle())
                .type(document.getDocumentType())
                .build());
    }

    @Override
    public void renamed(Document document, UUID actorId) {
        publish(EventTypes.DOCUMENT_UPDATED, document.getDocumentId(), actorId, DocumentUpdatedEvent.builder()
                .documentId(document.getDocumentId())
                .title(document.getTitle())
                .build());
    }

    @Override
    public void shared(Document document, UUID userId, DocumentRole access, UUID actorId) {
        publish(EventTypes.DOCUMENT_SHARED, document.getDocumentId(), actorId, DocumentSharedEvent.builder()
                .documentId(document.getDocumentId())
                .userId(userId)
                .access(access)
                .title(document.getTitle())
                .build());
    }

    @Override
    public void accessRevoked(UUID documentId, UUID userId, UUID actorId) {
        publish(EventTypes.DOCUMENT_ACCESS_REVOKED, documentId, actorId, DocumentAccessRevokedEvent.builder()
                .documentId(documentId)
                .userId(userId)
                .build());
    }

    @Override
    public void deleted(UUID documentId, UUID actorId) {
        publish(EventTypes.DOCUMENT_DELETED, documentId, actorId, DocumentDeletedEvent.builder()
                .documentId(documentId)
                .build());
    }

    private void publish(String topic, UUID documentId, UUID actorId, Object data) {
        events.publish(DomainEvent.builder().topic(topic).key(documentId).actorId(actorId).data(data).build());
    }
}
