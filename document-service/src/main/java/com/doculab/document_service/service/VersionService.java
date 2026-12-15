package com.doculab.document_service.service;

import com.doculab.document_service.dto.requests.PublishRequest;
import com.doculab.document_service.dto.requests.RestoreRequest;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.VersionResponse;
import com.doculab.document_service.dto.responses.VersionSummaryResponse;
import com.doculab.document_service.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface VersionService {
    /** Snapshots the working copy as the next version. Needs EDITOR. */
    VersionSummaryResponse publish(AuthenticatedUser user, UUID documentId, PublishRequest request);
    PageResponse<VersionSummaryResponse> list(AuthenticatedUser user, UUID documentId, Pageable pageable);
    VersionResponse get(AuthenticatedUser user, UUID documentId, int versionNumber);
    /** Copies a version's content into the working copy (a new revision, not a new version). Needs EDITOR. */
    DocumentResponse restore(AuthenticatedUser user, UUID documentId, int versionNumber, RestoreRequest request);
}
