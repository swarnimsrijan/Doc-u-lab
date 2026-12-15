package com.doculab.document_service.controller;

import com.doculab.document_service.dto.requests.ShareRequest;
import com.doculab.document_service.dto.responses.ApiResponse;
import com.doculab.document_service.dto.responses.CollaboratorResponse;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.SharingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Sharing. Target users are identified by id; clients resolve an email or username to an id with
 * user-service's {@code GET /api/v1/users/lookup}.
 */
@RestController
@RequestMapping("/api/v1/documents/{documentId}/collaborators")
@RequiredArgsConstructor
public class SharingController {

    private final SharingService sharingService;

    @GetMapping
    public ApiResponse<List<CollaboratorResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                        @PathVariable UUID documentId) {
        return ApiResponse.ok(null, sharingService.collaborators(user, documentId));
    }

    @PutMapping("/{userId}")
    public ApiResponse<CollaboratorResponse> share(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @PathVariable UUID documentId,
                                                   @PathVariable UUID userId,
                                                   @Valid @RequestBody ShareRequest request) {
        return ApiResponse.ok("Access granted.", sharingService.share(user, documentId, userId, request.role()));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable UUID documentId,
                                       @PathVariable UUID userId) {
        sharingService.revoke(user, documentId, userId);
        return ResponseEntity.noContent().build();
    }
}
