package com.doculab.comment_service.repository;

import com.doculab.comment_service.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommentRepository extends JpaRepository<Comment, UUID> {
    List<Comment> findByDocumentIdOrderByCreatedAtAsc(UUID documentId);
    Optional<Comment> findByCommentIdAndDocumentId(UUID commentId, UUID documentId);
    long countByDocumentIdAndDeletedAtIsNull(UUID documentId);
    Optional<Comment> findByCommenterIdAndIdempotencyKey(UUID commenterId, UUID idempotencyKey);
}
