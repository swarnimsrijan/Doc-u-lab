package com.doculab.document_service.service.impl;

import com.doculab.document_service.content.ContentValidator;
import com.doculab.document_service.content.Hashing;
import com.doculab.document_service.content.MemeNameGenerator;
import com.doculab.document_service.dto.requests.CreateDocumentRequest;
import com.doculab.document_service.dto.requests.RenameDocumentRequest;
import com.doculab.document_service.dto.requests.UpdateContentRequest;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.DocumentSummaryResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentContent;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentStatus;
import com.doculab.document_service.exceptions.Errors;
import com.doculab.document_service.mapper.DocumentMapper;
import com.doculab.document_service.repository.DocumentContentRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentAccessService;
import com.doculab.document_service.service.DocumentAccessService.Access;
import com.doculab.document_service.service.DocumentEventService;
import com.doculab.document_service.service.DocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {

    private final DocumentRepository documents;
    private final DocumentContentRepository contents;
    private final DocumentAccessService access;
    private final ContentValidator validator;
    private final MemeNameGenerator memeNames;
    private final DocumentEventService events;

    @Override
    @Transactional
    public DocumentResponse create(AuthenticatedUser user, CreateDocumentRequest request) {
        String content = request.content() == null ? request.type().emptyContent() : request.content();
        validator.validate(request.type(), content);

        Document document = new Document();
        document.setOwnerId(user.userId());
        document.setTitle(isBlank(request.title()) ? memeNames.next() : request.title().trim());
        document.setDocumentType(request.type());
        document.setStatus(DocumentStatus.DRAFT);
        document = documents.saveAndFlush(document);

        DocumentContent body = new DocumentContent();
        body.setDocumentId(document.getDocumentId());
        body.setContent(content);
        body.setContentHash(Hashing.sha256(content));
        body.setRevision(0);
        body.setUpdatedBy(user.userId());
        body.setUpdatedAt(Instant.now());
        body = contents.saveAndFlush(body);

        events.created(document, user.userId());
        log.info("Document {} ({}) created by {}", document.getDocumentId(), document.getDocumentType(), user.userId());
        return DocumentMapper.toResponse(document, body, AccessLevel.OWNER);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DocumentSummaryResponse> listAccessible(AuthenticatedUser user, Pageable pageable) {
        return PageResponse.of(documents.findAccessible(user.userId(), pageable)
                .map(d -> DocumentMapper.toSummary(d, access.resolve(d, user).orElse(AccessLevel.READER))));
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentResponse get(AuthenticatedUser user, UUID documentId) {
        Access granted = access.require(documentId, user, AccessLevel.READER);
        return DocumentMapper.toResponse(granted.document(), loadContent(documentId), granted.level());
    }

    @Override
    @Transactional
    public DocumentResponse updateContent(AuthenticatedUser user, UUID documentId, UpdateContentRequest request) {
        Access granted = access.require(documentId, user, AccessLevel.EDITOR);
        Document document = granted.document();
        validator.validate(document.getDocumentType(), request.content());

        int updated = contents.updateIfRevision(documentId, request.baseRevision(), request.content(),
                Hashing.sha256(request.content()), user.userId(), Instant.now());
        if (updated == 0) {
            throw Errors.editConflict(loadContent(documentId).getRevision());
        }
        document.setUpdatedAt(Instant.now());
        documents.saveAndFlush(document);
        return DocumentMapper.toResponse(document, loadContent(documentId), granted.level());
    }

    @Override
    @Transactional
    public DocumentResponse rename(AuthenticatedUser user, UUID documentId, RenameDocumentRequest request) {
        Access granted = access.require(documentId, user, AccessLevel.OWNER);
        Document document = granted.document();
        String previousTitle = document.getTitle();
        document.setTitle(request.title().trim());
        document = documents.saveAndFlush(document);
        if (!previousTitle.equals(document.getTitle())) {
            events.renamed(document, user.userId());
        }
        return DocumentMapper.toResponse(document, loadContent(documentId), granted.level());
    }

    @Override
    @Transactional
    public void delete(AuthenticatedUser user, UUID documentId) {
        Document document = access.require(documentId, user, AccessLevel.OWNER).document();
        document.setDeletedAt(Instant.now());
        documents.saveAndFlush(document);
        events.deleted(documentId, user.userId());
        log.info("Document {} deleted by {}", documentId, user.userId());
    }

    @Override
    @Transactional(readOnly = true)
    public Download download(AuthenticatedUser user, UUID documentId) {
        Document document = access.require(documentId, user, AccessLevel.READER).document();
        String filename = slug(document.getTitle()) + "." + document.getDocumentType().extension();
        return new Download(filename, document.getDocumentType().mediaType(),
                loadContent(documentId).getContent().getBytes(StandardCharsets.UTF_8));
    }

    private DocumentContent loadContent(UUID documentId) {
        // Content is created with the document, so a missing row means the document is gone.
        return contents.findById(documentId).orElseThrow(Errors::documentNotFound);
    }

    /** File-name-safe version of a title: letters, digits and dashes only. */
    static String slug(String title) {
        String slug = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (slug.length() > 80) {
            slug = slug.substring(0, 80).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "document" : slug;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
