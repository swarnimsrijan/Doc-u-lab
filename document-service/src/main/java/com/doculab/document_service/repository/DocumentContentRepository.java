package com.doculab.document_service.repository;

import com.doculab.document_service.entity.DocumentContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface DocumentContentRepository extends JpaRepository<DocumentContent, UUID> {

    /**
     * Compare-and-set edit: applies only if the stored revision still equals {@code baseRevision}.
     *
     * @return 1 if applied, 0 if someone else edited first
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE DocumentContent c
               SET c.content = :content, c.contentHash = :hash, c.revision = c.revision + 1,
                   c.updatedBy = :userId, c.updatedAt = :now
             WHERE c.documentId = :documentId AND c.revision = :baseRevision
            """)
    int updateIfRevision(@Param("documentId") UUID documentId,
                         @Param("baseRevision") long baseRevision,
                         @Param("content") String content,
                         @Param("hash") String hash,
                         @Param("userId") UUID userId,
                         @Param("now") Instant now);
}
