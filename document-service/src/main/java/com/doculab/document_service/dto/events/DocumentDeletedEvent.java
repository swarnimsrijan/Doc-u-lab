package com.doculab.document_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code document.deleted}. See KafkaTopics.md. */
@Builder
public record DocumentDeletedEvent(UUID documentId) {
}
