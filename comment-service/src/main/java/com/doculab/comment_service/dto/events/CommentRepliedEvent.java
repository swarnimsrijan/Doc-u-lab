package com.doculab.comment_service.dto.events;

import com.doculab.comment_service.enums.CommentType;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

/** Payload of {@code comment.replied}: like {@code comment.created}, plus whose comment was answered. */
@Builder
public record CommentRepliedEvent(UUID documentId, UUID commentId, UUID parentId, UUID parentAuthorId,
                                  UUID commenterId, CommentType type, String excerpt, List<String> mentions) {
}
