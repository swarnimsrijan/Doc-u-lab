package com.doculab.comment_service.dto.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EditCommentRequest(@NotBlank @Size(max = 5000) String text) {
}
