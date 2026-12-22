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

    CommentNode create(AuthenticatedUser user, UUID documentId, CreateCommentRequest request);

    CommentNode reply(AuthenticatedUser user, UUID documentId, UUID parentId, ReplyRequest request);

    CommentNode edit(AuthenticatedUser user, UUID documentId, UUID commentId, EditCommentRequest request);

    /** Soft delete: replies stay, the text and author are hidden. Deleting twice is a no-op. */
    void delete(AuthenticatedUser user, UUID documentId, UUID commentId);
}
