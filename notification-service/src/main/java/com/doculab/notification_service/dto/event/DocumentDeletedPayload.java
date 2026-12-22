package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

@Builder
public record DocumentDeletedPayload(UUID documentId) {
    public DocumentDeletedPayload {
        Payloads.required(documentId, "documentId");
    }
}
