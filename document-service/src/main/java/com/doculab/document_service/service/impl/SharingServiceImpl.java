package com.doculab.document_service.service.impl;

import com.doculab.document_service.dto.responses.CollaboratorResponse;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentPermission;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.exceptions.Errors;
import com.doculab.document_service.repository.DocumentPermissionRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentAccessService;
import com.doculab.document_service.service.DocumentEventService;
import com.doculab.document_service.service.SharingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SharingServiceImpl implements SharingService {

    private final DocumentAccessService access;
    private final DocumentPermissionRepository permissions;
    private final DocumentEventService events;

    @Override
    @Transactional(readOnly = true)
    public List<CollaboratorResponse> collaborators(AuthenticatedUser user, UUID documentId) {
        Document document = access.require(documentId, user, AccessLevel.READER).document();
        List<CollaboratorResponse> result = new ArrayList<>();
        result.add(new CollaboratorResponse(document.getOwnerId(), AccessLevel.OWNER, null, document.getCreatedAt()));
        for (DocumentPermission p : permissions.findByDocumentIdOrderByGrantedAtAsc(documentId)) {
            result.add(toResponse(p));
        }
        return result;
    }

    @Override
    @Transactional
    public CollaboratorResponse share(AuthenticatedUser user, UUID documentId, UUID targetUserId, DocumentRole role) {
        Document document = access.require(documentId, user, AccessLevel.OWNER).document();
        if (document.getOwnerId().equals(targetUserId)) {
            throw Errors.cannotShareWithOwner();
        }
        DocumentPermission permission = permissions.findByDocumentIdAndUserId(documentId, targetUserId)
                .orElseGet(() -> {
                    DocumentPermission p = new DocumentPermission();
                    p.setDocumentId(documentId);
                    p.setUserId(targetUserId);
                    return p;
                });
        // Only a new share or a changed role is news; re-sending the same role isn't.
        boolean changed = permission.getPermissionId() == null || permission.getRole() != role;
        permission.setRole(role);
        permission.setGrantedBy(user.userId());
        permission = permissions.saveAndFlush(permission);
        if (changed) {
            events.shared(document, targetUserId, role, user.userId());
        }
        log.info("Document {} shared with {} as {} by {}", documentId, targetUserId, role, user.userId());
        return toResponse(permission);
    }

    @Override
    @Transactional
    public void revoke(AuthenticatedUser user, UUID documentId, UUID targetUserId) {
        boolean leaving = user.userId().equals(targetUserId);
        access.require(documentId, user, leaving ? AccessLevel.READER : AccessLevel.OWNER);
        DocumentPermission permission = permissions.findByDocumentIdAndUserId(documentId, targetUserId)
                .orElseThrow(Errors::shareNotFound);
        permissions.delete(permission);
        events.accessRevoked(documentId, targetUserId, user.userId());
        log.info("Share of document {} for {} removed by {}", documentId, targetUserId, user.userId());
    }

    private static CollaboratorResponse toResponse(DocumentPermission p) {
        return new CollaboratorResponse(p.getUserId(), AccessLevel.of(p.getRole()), p.getGrantedBy(), p.getGrantedAt());
    }
}
