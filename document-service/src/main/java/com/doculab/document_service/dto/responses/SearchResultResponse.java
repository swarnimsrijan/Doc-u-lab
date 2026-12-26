package com.doculab.document_service.dto.responses;

import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentType;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One search hit: the document and a short excerpt around the matches (plain text parts). */
@Builder
public record SearchResultResponse(UUID documentId, String title, DocumentType type, AccessLevel myAccess,
                                   Instant updatedAt, List<SnippetPart> snippet) {
}
