package com.doculab.document_service.repository;

import com.doculab.document_service.entity.DocumentPermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentPermissionRepository extends JpaRepository<DocumentPermission, UUID> {
    Optional<DocumentPermission> findByDocumentIdAndUserId(UUID documentId, UUID userId);
    List<DocumentPermission> findByDocumentIdOrderByGrantedAtAsc(UUID documentId);
}
