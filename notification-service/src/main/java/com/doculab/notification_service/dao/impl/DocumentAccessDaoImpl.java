package com.doculab.notification_service.dao.impl;

import com.doculab.notification_service.dao.DocumentAccessDao;
import com.doculab.notification_service.model.KnownDocument;
import com.doculab.notification_service.repository.DocumentMemberRepository;
import com.doculab.notification_service.repository.KnownDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DocumentAccessDaoImpl implements DocumentAccessDao {

    private final KnownDocumentRepository documents;
    private final DocumentMemberRepository members;

    @Override
    public void saveDocument(UUID documentId, UUID ownerId, String title, Instant at) {
        documents.upsert(documentId, ownerId, title, at);
    }

    @Override
    public void rename(UUID documentId, String title, Instant at) {
        documents.updateTitle(documentId, title, at);
    }

    @Override
    public void deleteDocument(UUID documentId) {
        members.deleteAllForDocument(documentId);
        documents.deleteDocument(documentId);
    }

    @Override
    public void grant(UUID documentId, UUID userId, String role, Instant at) {
        members.upsert(documentId, userId, role, at);
    }

    @Override
    public void revoke(UUID documentId, UUID userId) {
        members.deleteMember(documentId, userId);
    }

    @Override
    public Optional<KnownDocument> find(UUID documentId) {
        return documents.findById(documentId);
    }

    @Override
    public Set<UUID> withAccess(UUID documentId, Collection<UUID> userIds) {
        Optional<KnownDocument> document = documents.findById(documentId);
        if (document.isEmpty() || userIds.isEmpty()) {
            return Set.of();
        }
        Set<UUID> allowed = new HashSet<>(members.findMembersAmong(documentId, userIds));
        if (userIds.contains(document.get().getOwnerId())) {
            allowed.add(document.get().getOwnerId());
        }
        return allowed;
    }
}
