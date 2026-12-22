package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

@Builder
public record DocumentUpdatedPayload(UUID documentId, String title) {
    public DocumentUpdatedPayload {
        Payloads.required(documentId, "documentId");
    }
}
