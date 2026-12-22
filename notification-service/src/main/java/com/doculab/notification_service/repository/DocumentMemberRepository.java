package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.DocumentMember;
import com.doculab.notification_service.model.DocumentMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DocumentMemberRepository extends JpaRepository<DocumentMember, DocumentMemberId> {

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO document_members (document_id, user_id, role, updated_at) VALUES (:doc, :user, :role, :at)
            ON CONFLICT (document_id, user_id) DO UPDATE SET role = EXCLUDED.role, updated_at = EXCLUDED.updated_at
            """)
    void upsert(@Param("doc") UUID documentId, @Param("user") UUID userId, @Param("role") String role,
                @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM DocumentMember m WHERE m.id.documentId = :doc AND m.id.userId = :user")
    int deleteMember(@Param("doc") UUID documentId, @Param("user") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM DocumentMember m WHERE m.id.documentId = :doc")
    int deleteAllForDocument(@Param("doc") UUID documentId);

    @Query("SELECT m.id.userId FROM DocumentMember m WHERE m.id.documentId = :doc AND m.id.userId IN :users")
    List<UUID> findMembersAmong(@Param("doc") UUID documentId, @Param("users") Collection<UUID> userIds);
}
