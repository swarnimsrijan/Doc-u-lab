package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

@Builder
public record DocumentAccessRevokedPayload(UUID documentId, UUID userId) {
    public DocumentAccessRevokedPayload {
        Payloads.required(documentId, "documentId");
        Payloads.required(userId, "userId");
    }
}
