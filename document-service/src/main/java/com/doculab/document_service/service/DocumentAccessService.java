package com.doculab.document_service.service;

import com.doculab.document_service.entity.Document;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.exceptions.Errors;
import com.doculab.document_service.repository.DocumentPermissionRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Decides what a caller may do with a document. Callers with no access at all get 404, so
 * document ids can't be probed; callers with too little access get 403.
 */
@Service
@RequiredArgsConstructor
public class DocumentAccessService {

    private final DocumentRepository documents;
    private final DocumentPermissionRepository permissions;

    public record Access(Document document, AccessLevel level) {
    }

    @Transactional(readOnly = true)
    public Access require(UUID documentId, AuthenticatedUser user, AccessLevel required) {
        Document document = documents.findByDocumentIdAndDeletedAtIsNull(documentId)
                .orElseThrow(Errors::documentNotFound);
        AccessLevel level = resolve(document, user).orElseThrow(Errors::documentNotFound);
        if (!level.atLeast(required)) {
            throw Errors.insufficientRole(required.name());
        }
        return new Access(document, level);
    }

    @Transactional(readOnly = true)
    public Optional<AccessLevel> resolve(Document document, AuthenticatedUser user) {
        if (document.getOwnerId().equals(user.userId())) {
            return Optional.of(AccessLevel.OWNER);
        }
        Optional<AccessLevel> shared = permissions.findByDocumentIdAndUserId(document.getDocumentId(), user.userId())
                .map(p -> AccessLevel.of(p.getRole()));
        if (user.admin()) {
            return Optional.of(AccessLevel.ADMIN);
        }
        return shared;
    }
}
