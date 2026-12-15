package com.doculab.document_service.service;

import com.doculab.document_service.dto.requests.CreateDocumentRequest;
import com.doculab.document_service.dto.requests.RenameDocumentRequest;
import com.doculab.document_service.dto.requests.UpdateContentRequest;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.DocumentSummaryResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface DocumentService {
    /** The caller becomes the owner. */
    DocumentResponse create(AuthenticatedUser user, CreateDocumentRequest request);
    PageResponse<DocumentSummaryResponse> listAccessible(AuthenticatedUser user, Pageable pageable);
    DocumentResponse get(AuthenticatedUser user, UUID documentId);
    /** Needs EDITOR. Fails with EDIT_CONFLICT if baseRevision is not the current revision. */
    DocumentResponse updateContent(AuthenticatedUser user, UUID documentId, UpdateContentRequest request);
    /** Needs OWNER (or admin). */
    DocumentResponse rename(AuthenticatedUser user, UUID documentId, RenameDocumentRequest request);
    /** Soft delete. Needs OWNER (or admin). */
    void delete(AuthenticatedUser user, UUID documentId);
    Download download(AuthenticatedUser user, UUID documentId);

    record Download(String filename, org.springframework.http.MediaType mediaType, byte[] body) {
    }
}
