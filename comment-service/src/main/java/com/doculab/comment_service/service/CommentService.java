package com.doculab.comment_service.service;

import com.doculab.comment_service.client.DocumentAccessClient;
import com.doculab.comment_service.client.DocumentAccessClient.DocumentAccess;
import com.doculab.comment_service.dto.requests.CreateCommentRequest;
import com.doculab.comment_service.dto.requests.EditCommentRequest;
import com.doculab.comment_service.dto.requests.ReplyRequest;
import com.doculab.comment_service.dto.responses.CommentNode;
import com.doculab.comment_service.entity.Comment;
import com.doculab.comment_service.enums.AccessLevel;
import com.doculab.comment_service.exceptions.Errors;
import com.doculab.comment_service.repository.CommentRepository;
import com.doculab.comment_service.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Threaded comments. Anyone with any access to a document may read and write comments; authors
 * edit their own; the author or the document owner (or an admin) may delete.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentService {

    static final int MAX_DEPTH = 50;

    private final CommentRepository comments;
    private final DocumentAccessClient documents;

    @Transactional(readOnly = true)
    public List<CommentNode> thread(AuthenticatedUser user, UUID documentId, String segmentId) {
        requireAccess(user, documentId);
        List<CommentNode> tree = CommentTree.build(comments.findByDocumentIdOrderByCreatedAtAsc(documentId));
        if (segmentId == null) {
            return tree;
        }
        return tree.stream().filter(n -> segmentId.equals(n.segmentId())).toList();
    }

    @Transactional
    public CommentNode create(AuthenticatedUser user, UUID documentId, CreateCommentRequest request) {
        requireAccess(user, documentId);
        Comment comment = new Comment();
        comment.setDocumentId(documentId);
        comment.setDepth(0);
        comment.setCommenterId(user.userId());
        comment.setType(request.type());
        comment.setSegmentId(blankToNull(request.segmentId()));
        comment.setTargetUserId(request.targetUserId());
        comment.setText(request.text().trim());
        comment = comments.saveAndFlush(comment);
        log.info("Comment {} on document {} by {}", comment.getCommentId(), documentId, user.userId());
        return CommentTree.toNode(comment, List.of());
    }

    @Transactional
    public CommentNode reply(AuthenticatedUser user, UUID documentId, UUID parentId, ReplyRequest request) {
        requireAccess(user, documentId);
        Comment parent = load(documentId, parentId);
        if (parent.isDeleted()) {
            throw Errors.commentDeleted();
        }
        if (parent.getDepth() + 1 > MAX_DEPTH) {
            throw Errors.threadTooDeep(MAX_DEPTH);
        }
        Comment reply = new Comment();
        reply.setDocumentId(documentId);
        reply.setParentId(parentId);
        reply.setDepth(parent.getDepth() + 1);
        reply.setCommenterId(user.userId());
        reply.setType(request.type() == null ? parent.getType() : request.type());
        reply.setSegmentId(parent.getSegmentId());
        // A reply is addressed to the person being replied to.
        reply.setTargetUserId(parent.getCommenterId());
        reply.setText(request.text().trim());
        reply = comments.saveAndFlush(reply);
        return CommentTree.toNode(reply, List.of());
    }

    @Transactional
    public CommentNode edit(AuthenticatedUser user, UUID documentId, UUID commentId, EditCommentRequest request) {
        requireAccess(user, documentId);
        Comment comment = load(documentId, commentId);
        if (comment.isDeleted()) {
            throw Errors.commentDeleted();
        }
        if (!comment.getCommenterId().equals(user.userId())) {
            throw Errors.notAuthor();
        }
        comment.setText(request.text().trim());
        comment.setUpdatedAt(Instant.now());
        return CommentTree.toNode(comments.saveAndFlush(comment), List.of());
    }

    /** Soft delete: replies stay, the text and author are hidden. Deleting twice is a no-op. */
    @Transactional
    public void delete(AuthenticatedUser user, UUID documentId, UUID commentId) {
        DocumentAccess access = requireAccess(user, documentId);
        Comment comment = load(documentId, commentId);
        boolean author = comment.getCommenterId().equals(user.userId());
        if (!author && !access.level().atLeast(AccessLevel.OWNER)) {
            throw Errors.cannotDelete();
        }
        if (!comment.isDeleted()) {
            comment.setDeletedAt(Instant.now());
            comment.setText(null);
            comments.saveAndFlush(comment);
            log.info("Comment {} deleted by {}", commentId, user.userId());
        }
    }

    private DocumentAccess requireAccess(AuthenticatedUser user, UUID documentId) {
        return documents.access(user, documentId).orElseThrow(Errors::documentNotFound);
    }

    private Comment load(UUID documentId, UUID commentId) {
        return comments.findByCommentIdAndDocumentId(commentId, documentId).orElseThrow(Errors::commentNotFound);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
