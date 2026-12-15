package com.doculab.document_service.controller;

import com.doculab.document_service.dto.requests.PublishRequest;
import com.doculab.document_service.dto.requests.RestoreRequest;
import com.doculab.document_service.dto.responses.ApiResponse;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.VersionResponse;
import com.doculab.document_service.dto.responses.VersionSummaryResponse;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.VersionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents/{documentId}/versions")
@RequiredArgsConstructor
public class VersionController {

    private final VersionService versionService;

    @PostMapping
    public ResponseEntity<ApiResponse<VersionSummaryResponse>> publish(@AuthenticationPrincipal AuthenticatedUser user,
                                                                       @PathVariable UUID documentId,
                                                                       @Valid @RequestBody(required = false) PublishRequest request) {
        PublishRequest body = request == null ? new PublishRequest(null) : request;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Version published.", versionService.publish(user, documentId, body)));
    }

    /** Newest first, without content. */
    @GetMapping
    public ApiResponse<PageResponse<VersionSummaryResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                                  @PathVariable UUID documentId,
                                                                  @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.ok(null, versionService.list(user, documentId,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())));
    }

    @GetMapping("/{versionNumber}")
    public ApiResponse<VersionResponse> get(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable UUID documentId,
                                            @PathVariable int versionNumber) {
        return ApiResponse.ok(null, versionService.get(user, documentId, versionNumber));
    }

    @PostMapping("/{versionNumber}/restore")
    public ApiResponse<DocumentResponse> restore(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @PathVariable UUID documentId,
                                                 @PathVariable int versionNumber,
                                                 @Valid @RequestBody RestoreRequest request) {
        return ApiResponse.ok("Version restored to the working copy.",
                versionService.restore(user, documentId, versionNumber, request));
    }
}
