package com.doculab.comment_service.entity;

import com.doculab.comment_service.enums.CommentType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "comments")
@Getter
@Setter
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "comment_id")
    private UUID commentId;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "parent_id", updatable = false)
    private UUID parentId;

    @Column(name = "depth", nullable = false, updatable = false)
    private int depth;

    @Column(name = "commenter_id", nullable = false, updatable = false)
    private UUID commenterId;

    @Enumerated(EnumType.STRING)
    @Column(name = "comment_type", nullable = false, length = 20)
    private CommentType type;

    @Column(name = "segment_id", length = 100, updatable = false)
    private String segmentId;

    @Column(name = "target_user_id", updatable = false)
    private UUID targetUserId;

    @Column(name = "text", length = 5000)
    private String text;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Client-generated key that makes creating this comment safe to retry (per author). */
    @Column(name = "idempotency_key", updatable = false)
    private UUID idempotencyKey;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
