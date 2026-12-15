package com.doculab.document_service.dto.responses;

import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentStatus;
import com.doculab.document_service.enums.DocumentType;

import java.time.Instant;
import java.util.UUID;

public record DocumentSummaryResponse(
        UUID documentId,
        String title,
        DocumentType type,
        DocumentStatus status,
        UUID ownerId,
        AccessLevel myAccess,
        int currentVersion,
        Instant createdAt,
        Instant updatedAt) {
}
