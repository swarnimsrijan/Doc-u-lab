package com.doculab.comment_service.dto.responses;

import com.doculab.comment_service.enums.CommentType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A comment with its replies, Reddit-style. A deleted comment that still has replies keeps its
 * place with {@code deleted=true} and no text or author.
 */
public record CommentNode(
        UUID commentId,
        UUID parentId,
        UUID commenterId,
        CommentType type,
        String segmentId,
        UUID targetUserId,
        String text,
        boolean deleted,
        boolean edited,
        Instant createdAt,
        Instant updatedAt,
        List<CommentNode> replies) {
}
