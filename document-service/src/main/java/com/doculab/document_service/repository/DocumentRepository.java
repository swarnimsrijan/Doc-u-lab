package com.doculab.document_service.repository;

import com.doculab.document_service.entity.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByDocumentIdAndDeletedAtIsNull(UUID documentId);

    /** Row-locks the document so concurrent publishes get consecutive version numbers. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Document d WHERE d.documentId = :documentId AND d.deletedAt IS NULL")
    Optional<Document> lockForUpdate(@Param("documentId") UUID documentId);

    /** Documents the user owns or has been shared, excluding deleted ones. */
    @Query("""
            SELECT d FROM Document d
            WHERE d.deletedAt IS NULL
              AND (d.ownerId = :userId
                   OR EXISTS (SELECT 1 FROM DocumentPermission p
                              WHERE p.documentId = d.documentId AND p.userId = :userId))
            """)
    Page<Document> findAccessible(@Param("userId") UUID userId, Pageable pageable);
}
