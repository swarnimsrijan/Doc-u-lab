package com.doculab.comment_service.dto.events;

import com.doculab.comment_service.enums.CommentType;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

/**
 * Payload of {@code comment.created}. Carries an excerpt and the mentioned usernames, never the
 * full text. {@code targetUserId} is who the comment is addressed to, if anyone. See KafkaTopics.md.
 */
@Builder
public record CommentCreatedEvent(UUID documentId, UUID commentId, UUID commenterId, CommentType type,
                                  UUID targetUserId, String excerpt, List<String> mentions) {
}
