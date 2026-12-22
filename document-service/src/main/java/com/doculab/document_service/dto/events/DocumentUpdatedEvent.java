package com.doculab.document_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code document.updated} (renames only). See KafkaTopics.md. */
@Builder
public record DocumentUpdatedEvent(UUID documentId, String title) {
}
