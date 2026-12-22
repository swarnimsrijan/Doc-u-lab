package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.KnownDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface KnownDocumentRepository extends JpaRepository<KnownDocument, UUID> {

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO known_documents (document_id, owner_id, title, updated_at) VALUES (:id, :owner, :title, :at)
            ON CONFLICT (document_id) DO UPDATE SET owner_id = EXCLUDED.owner_id, title = EXCLUDED.title,
                                                    updated_at = EXCLUDED.updated_at
            """)
    void upsert(@Param("id") UUID documentId, @Param("owner") UUID ownerId, @Param("title") String title,
                @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE KnownDocument d SET d.title = :title, d.updatedAt = :at WHERE d.documentId = :id")
    int updateTitle(@Param("id") UUID documentId, @Param("title") String title, @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM KnownDocument d WHERE d.documentId = :id")
    int deleteDocument(@Param("id") UUID documentId);
}
