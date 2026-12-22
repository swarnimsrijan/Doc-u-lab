package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

@Builder
public record DocumentCreatedPayload(UUID documentId, UUID ownerId, String title) {
    public DocumentCreatedPayload {
        Payloads.required(documentId, "documentId");
        Payloads.required(ownerId, "ownerId");
    }
}
