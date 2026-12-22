package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

/** {@code access} is READER or EDITOR. */
@Builder
public record DocumentSharedPayload(UUID documentId, UUID userId, String access, String title) {
    public DocumentSharedPayload {
        Payloads.required(documentId, "documentId");
        Payloads.required(userId, "userId");
        Payloads.required(access, "access");
    }
}
