package com.doculab.document_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code document.access.revoked}: {@code userId} can no longer open the document. See KafkaTopics.md. */
@Builder
public record DocumentAccessRevokedEvent(UUID documentId, UUID userId) {
}
