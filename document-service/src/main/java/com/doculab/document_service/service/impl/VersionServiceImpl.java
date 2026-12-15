package com.doculab.document_service.service.impl;

import com.doculab.document_service.dto.requests.PublishRequest;
import com.doculab.document_service.dto.requests.RestoreRequest;
import com.doculab.document_service.dto.requests.UpdateContentRequest;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.VersionResponse;
import com.doculab.document_service.dto.responses.VersionSummaryResponse;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentContent;
import com.doculab.document_service.entity.DocumentVersion;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentStatus;
import com.doculab.document_service.exceptions.Errors;
import com.doculab.document_service.repository.DocumentContentRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.repository.DocumentVersionRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentAccessService;
import com.doculab.document_service.service.DocumentService;
import com.doculab.document_service.service.VersionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VersionServiceImpl implements VersionService {

    private final DocumentAccessService access;
    private final DocumentRepository documents;
    private final DocumentContentRepository contents;
    private final DocumentVersionRepository versions;
    private final DocumentService documentService;

    @Override
    @Transactional
    public VersionSummaryResponse publish(AuthenticatedUser user, UUID documentId, PublishRequest request) {
        // Lock before the access check loads the row, so this transaction sees the latest version number.
        documents.lockForUpdate(documentId).orElseThrow(Errors::documentNotFound);
        Document document = access.require(documentId, user, AccessLevel.EDITOR).document();
        DocumentContent content = contents.findById(documentId).orElseThrow(Errors::documentNotFound);

        int latest = document.getCurrentVersion();
        if (latest > 0) {
            DocumentVersion previous = versions.findByDocumentIdAndVersionNumber(documentId, latest)
                    .orElseThrow(Errors::versionNotFound);
            if (previous.getContentHash().equals(content.getContentHash()) && previous.getTitle().equals(document.getTitle())) {
                throw Errors.nothingToPublish(latest);
            }
        }

        DocumentVersion version = new DocumentVersion();
        version.setDocumentId(documentId);
        version.setVersionNumber(latest + 1);
        version.setTitle(document.getTitle());
        version.setContent(content.getContent());
        version.setContentHash(content.getContentHash());
        version.setPublishedBy(user.userId());
        version.setChangeSummary(request.changeSummary() == null ? null : request.changeSummary().trim());
        version = versions.saveAndFlush(version);

        document.setCurrentVersion(version.getVersionNumber());
        document.setStatus(DocumentStatus.PUBLISHED);
        documents.saveAndFlush(document);
        log.info("Document {} version {} published by {}", documentId, version.getVersionNumber(), user.userId());
        return toSummary(version);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VersionSummaryResponse> list(AuthenticatedUser user, UUID documentId, Pageable pageable) {
        access.require(documentId, user, AccessLevel.READER);
        return PageResponse.of(versions.findByDocumentIdOrderByVersionNumberDesc(documentId, pageable).map(VersionServiceImpl::toSummary));
    }

    @Override
    @Transactional(readOnly = true)
    public VersionResponse get(AuthenticatedUser user, UUID documentId, int versionNumber) {
        access.require(documentId, user, AccessLevel.READER);
        DocumentVersion v = load(documentId, versionNumber);
        return new VersionResponse(v.getVersionNumber(), v.getTitle(), v.getChangeSummary(), v.getPublishedBy(),
                v.getPublishedAt(), v.getContentHash(), v.getContent());
    }

    @Override
    @Transactional
    public DocumentResponse restore(AuthenticatedUser user, UUID documentId, int versionNumber, RestoreRequest request) {
        access.require(documentId, user, AccessLevel.EDITOR);
        DocumentVersion v = load(documentId, versionNumber);
        // Goes through the normal edit path: same validation, same conflict check.
        return documentService.updateContent(user, documentId, new UpdateContentRequest(v.getContent(), request.baseRevision()));
    }

    private DocumentVersion load(UUID documentId, int versionNumber) {
        return versions.findByDocumentIdAndVersionNumber(documentId, versionNumber).orElseThrow(Errors::versionNotFound);
    }

    private static VersionSummaryResponse toSummary(DocumentVersion v) {
        return new VersionSummaryResponse(v.getVersionNumber(), v.getTitle(), v.getChangeSummary(), v.getPublishedBy(),
                v.getPublishedAt(), v.getContentHash());
    }
}
