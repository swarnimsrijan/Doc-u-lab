package com.doculab.comment_service.exceptions;

import org.springframework.http.HttpStatus;

public final class Errors {

    private Errors() {}

    /** Also used when the caller can't see the document, so ids can't be probed. */
    public static ApiException documentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document not found.");
    }

    public static ApiException commentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", "Comment not found.");
    }

    public static ApiException commentDeleted() {
        return new ApiException(HttpStatus.CONFLICT, "COMMENT_DELETED", "That comment has been deleted.");
    }

    public static ApiException notAuthor() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_AUTHOR", "Only the author can edit this comment.");
    }

    public static ApiException cannotDelete() {
        return new ApiException(HttpStatus.FORBIDDEN, "CANNOT_DELETE",
                "Only the author or the document owner can delete this comment.");
    }

    public static ApiException idempotencyKeyReused() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                "This Idempotency-Key was already used for a different comment.");
    }

    public static ApiException threadTooDeep(int max) {
        return new ApiException(HttpStatus.BAD_REQUEST, "THREAD_TOO_DEEP", "Replies can nest at most " + max + " levels.");
    }
}
