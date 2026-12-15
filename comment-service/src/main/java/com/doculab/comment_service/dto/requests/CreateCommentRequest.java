package com.doculab.comment_service.dto.requests;

import com.doculab.comment_service.enums.CommentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * @param segmentId    optional block/segment id; omit to comment on the whole document
 * @param targetUserId optional: who the comment is for (e.g. the segment's last editor)
 */
public record CreateCommentRequest(
        @NotBlank @Size(max = 5000) String text,
        @NotNull CommentType type,
        @Size(max = 100) String segmentId,
        UUID targetUserId) {
}
