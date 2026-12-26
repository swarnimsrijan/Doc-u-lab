package com.doculab.document_service.dao;

import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.enums.DocumentType;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full-text search, always limited to documents the user can open. */
public interface DocumentSearchDao {

    /** Best matches first (title matches weigh double), then most recently changed. */
    List<Hit> search(UUID userId, String tsQuery, int limit, long offset);

    long count(UUID userId, String tsQuery);

    /** @param role the user's share, or null if they own the document */
    @Builder
    record Hit(UUID documentId, String title, DocumentType type, UUID ownerId, DocumentRole role,
               Instant updatedAt, String headline) {
    }
}
