package com.doculab.comment_service.service;

import com.doculab.comment_service.dto.requests.CreateCommentRequest;
import com.doculab.comment_service.dto.requests.EditCommentRequest;
import com.doculab.comment_service.dto.requests.ReplyRequest;
import com.doculab.comment_service.dto.responses.CommentNode;
import com.doculab.comment_service.security.AuthenticatedUser;

import java.util.List;
import java.util.UUID;

/**
 * Threaded comments. Anyone with any access to a document may read and write comments; authors
 * edit their own; the author or the document owner (or an admin) may delete.
 */
public interface CommentService {

    /** The whole thread as a tree, optionally only one segment's comments. */
    List<CommentNode> thread(AuthenticatedUser user, UUID documentId, String segmentId);

    default CommentNode create(AuthenticatedUser user, UUID documentId, CreateCommentRequest request) {
        return create(user, documentId, request, null);
    }

    /**
     * @param idempotencyKey optional client-generated key: repeating a request with the same key
     *                       returns the comment created the first time (no duplicate, no event)
     */
    CommentNode create(AuthenticatedUser user, UUID documentId, CreateCommentRequest request, UUID idempotencyKey);

    default CommentNode reply(AuthenticatedUser user, UUID documentId, UUID parentId, ReplyRequest request) {
        return reply(user, documentId, parentId, request, null);
    }

    /** @param idempotencyKey as for {@link #create(AuthenticatedUser, UUID, CreateCommentRequest, UUID)} */
    CommentNode reply(AuthenticatedUser user, UUID documentId, UUID parentId, ReplyRequest request, UUID idempotencyKey);

    CommentNode edit(AuthenticatedUser user, UUID documentId, UUID commentId, EditCommentRequest request);

    /** Soft delete: replies stay, the text and author are hidden. Deleting twice is a no-op. */
    void delete(AuthenticatedUser user, UUID documentId, UUID commentId);
}
