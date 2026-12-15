package com.doculab.document_service.dto.responses;

import com.doculab.document_service.enums.AccessLevel;

import java.time.Instant;
import java.util.UUID;

/** Someone with access to a document. The owner is listed first with level OWNER. */
public record CollaboratorResponse(UUID userId, AccessLevel access, UUID grantedBy, Instant grantedAt) {
}
