package com.doculab.comment_service.controller;

import com.doculab.comment_service.dto.requests.CreateCommentRequest;
import com.doculab.comment_service.dto.requests.EditCommentRequest;
import com.doculab.comment_service.dto.requests.ReplyRequest;
import com.doculab.comment_service.dto.responses.ApiResponse;
import com.doculab.comment_service.dto.responses.CommentNode;
import com.doculab.comment_service.security.AuthenticatedUser;
import com.doculab.comment_service.service.CommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents/{documentId}/comments")
@RequiredArgsConstructor
public class CommentController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final CommentService commentService;

    /** The whole thread as a tree, optionally only one segment's comments. */
    @GetMapping
    public ApiResponse<List<CommentNode>> thread(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @PathVariable UUID documentId,
                                                 @RequestParam(required = false) String segmentId) {
        return ApiResponse.ok(null, commentService.thread(user, documentId, segmentId));
    }

    /**
     * {@code Idempotency-Key} (optional, a UUID the client generates): retrying with the same key
     * returns the comment created the first time, so a request queued offline is safe to resend.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<CommentNode>> create(@AuthenticationPrincipal AuthenticatedUser user,
                                                           @PathVariable UUID documentId,
                                                           @RequestHeader(name = IDEMPOTENCY_KEY, required = false) UUID idempotencyKey,
                                                           @Valid @RequestBody CreateCommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Comment added.", commentService.create(user, documentId, request, idempotencyKey)));
    }

    @PostMapping("/{commentId}/replies")
    public ResponseEntity<ApiResponse<CommentNode>> reply(@AuthenticationPrincipal AuthenticatedUser user,
                                                          @PathVariable UUID documentId,
                                                          @PathVariable UUID commentId,
                                                          @RequestHeader(name = IDEMPOTENCY_KEY, required = false) UUID idempotencyKey,
                                                          @Valid @RequestBody ReplyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Reply added.", commentService.reply(user, documentId, commentId, request, idempotencyKey)));
    }

    @PatchMapping("/{commentId}")
    public ApiResponse<CommentNode> edit(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID documentId,
                                         @PathVariable UUID commentId,
                                         @Valid @RequestBody EditCommentRequest request) {
        return ApiResponse.ok("Comment updated.", commentService.edit(user, documentId, commentId, request));
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable UUID documentId,
                                       @PathVariable UUID commentId) {
        commentService.delete(user, documentId, commentId);
        return ResponseEntity.noContent().build();
    }
}
