package com.doculab.document_service.dto.events;

import com.doculab.document_service.enums.DocumentRole;
import lombok.Builder;

import java.util.UUID;

/** Payload of {@code document.shared}: {@code userId} can now open the document with {@code access}. See KafkaTopics.md. */
@Builder
public record DocumentSharedEvent(UUID documentId, UUID userId, DocumentRole access, String title) {
}
