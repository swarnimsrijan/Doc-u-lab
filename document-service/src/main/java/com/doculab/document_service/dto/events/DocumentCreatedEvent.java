package com.doculab.document_service.dto.events;

import com.doculab.document_service.enums.DocumentType;
import lombok.Builder;

import java.util.UUID;

/** Payload of {@code document.created}. See KafkaTopics.md. */
@Builder
public record DocumentCreatedEvent(UUID documentId, UUID ownerId, String title, DocumentType type) {
}
