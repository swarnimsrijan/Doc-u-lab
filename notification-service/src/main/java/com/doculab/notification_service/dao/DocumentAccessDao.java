package com.doculab.notification_service.dao;

import com.doculab.notification_service.model.KnownDocument;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** This service's copy of who can see each document. */
public interface DocumentAccessDao {

    void saveDocument(UUID documentId, UUID ownerId, String title, Instant at);

    void rename(UUID documentId, String title, Instant at);

    /** Forgets the document and everyone it was shared with. */
    void deleteDocument(UUID documentId);

    void grant(UUID documentId, UUID userId, String role, Instant at);

    void revoke(UUID documentId, UUID userId);

    Optional<KnownDocument> find(UUID documentId);

    /** Those of {@code userIds} who are the owner or a member. Empty if the document is unknown. */
    Set<UUID> withAccess(UUID documentId, Collection<UUID> userIds);
}
