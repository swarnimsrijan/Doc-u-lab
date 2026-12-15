package com.doculab.document_service.mapper;

import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.DocumentSummaryResponse;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentContent;
import com.doculab.document_service.enums.AccessLevel;

public final class DocumentMapper {

    private DocumentMapper() {}

    public static DocumentSummaryResponse toSummary(Document d, AccessLevel access) {
        return new DocumentSummaryResponse(d.getDocumentId(), d.getTitle(), d.getDocumentType(), d.getStatus(),
                d.getOwnerId(), access, d.getCurrentVersion(), d.getCreatedAt(), d.getUpdatedAt());
    }

    public static DocumentResponse toResponse(Document d, DocumentContent c, AccessLevel access) {
        return new DocumentResponse(d.getDocumentId(), d.getTitle(), d.getDocumentType(), d.getStatus(),
                d.getOwnerId(), access, d.getCurrentVersion(), c.getContent(), c.getRevision(),
                c.getUpdatedBy(), c.getUpdatedAt(), d.getCreatedAt(), d.getUpdatedAt());
    }
}
