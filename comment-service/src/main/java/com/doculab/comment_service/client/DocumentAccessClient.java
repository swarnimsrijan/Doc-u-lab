package com.doculab.comment_service.client;

import com.doculab.comment_service.enums.AccessLevel;
import com.doculab.comment_service.security.AuthenticatedUser;

import java.util.Optional;
import java.util.UUID;

/** Asks document-service what access the caller has to a document. */
public interface DocumentAccessClient {

    /** Empty when the caller has no access or the document doesn't exist. */
    Optional<DocumentAccess> access(AuthenticatedUser user, UUID documentId);

    /** @param ownerId the document owner, who is notified about whole-document comments */
    record DocumentAccess(AccessLevel level, UUID ownerId) {
    }
}
