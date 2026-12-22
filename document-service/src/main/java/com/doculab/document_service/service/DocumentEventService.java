package com.doculab.document_service.service;

import com.doculab.document_service.entity.Document;
import com.doculab.document_service.enums.DocumentRole;

import java.util.UUID;

/**
 * Announces document changes (see KafkaTopics.md). Every method must be called inside the
 * transaction that makes the change: events go through the transactional outbox.
 */
public interface DocumentEventService {

    void created(Document document, UUID actorId);

    void renamed(Document document, UUID actorId);

    void shared(Document document, UUID userId, DocumentRole access, UUID actorId);

    void accessRevoked(UUID documentId, UUID userId, UUID actorId);

    void deleted(UUID documentId, UUID actorId);
}
