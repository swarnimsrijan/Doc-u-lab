package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.List;
import java.util.UUID;

/**
 * Data of {@code comment.created} and {@code comment.replied}. A new comment may have a
 * {@code targetUserId}; a reply has {@code parentId} and {@code parentAuthorId}.
 */
@Builder
public record CommentPayload(UUID documentId, UUID commentId, UUID commenterId, UUID targetUserId,
                             UUID parentId, UUID parentAuthorId, String excerpt, List<String> mentions) {
    public CommentPayload {
        Payloads.required(documentId, "documentId");
        Payloads.required(commentId, "commentId");
        Payloads.required(commenterId, "commenterId");
        mentions = mentions == null ? List.of() : List.copyOf(mentions);
    }
}
