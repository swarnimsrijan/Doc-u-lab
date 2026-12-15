package com.doculab.document_service.dto.responses;

import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentStatus;
import com.doculab.document_service.enums.DocumentType;

import java.time.Instant;
import java.util.UUID;

/** A document with its working-copy content. Send {@code revision} back as baseRevision when editing. */
public record DocumentResponse(
        UUID documentId,
        String title,
        DocumentType type,
        DocumentStatus status,
        UUID ownerId,
        AccessLevel myAccess,
        int currentVersion,
        String content,
        long revision,
        UUID contentUpdatedBy,
        Instant contentUpdatedAt,
        Instant createdAt,
        Instant updatedAt) {
}
