package com.doculab.comment_service.dto.requests;

import com.doculab.comment_service.enums.CommentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param type optional; defaults to the parent's type */
public record ReplyRequest(@NotBlank @Size(max = 5000) String text, CommentType type) {
}
