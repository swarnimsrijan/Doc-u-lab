package com.doculab.document_service.controller;

import com.doculab.document_service.dto.requests.CreateDocumentRequest;
import com.doculab.document_service.dto.requests.RenameDocumentRequest;
import com.doculab.document_service.dto.requests.SearchRequest;
import com.doculab.document_service.dto.requests.UpdateContentRequest;
import com.doculab.document_service.dto.responses.ApiResponse;
import com.doculab.document_service.dto.responses.DocumentResponse;
import com.doculab.document_service.dto.responses.DocumentSummaryResponse;
import com.doculab.document_service.dto.responses.PageResponse;
import com.doculab.document_service.dto.responses.SearchResultResponse;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentService;
import com.doculab.document_service.service.SearchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final SearchService searchService;

    @PostMapping
    public ResponseEntity<ApiResponse<DocumentResponse>> create(@AuthenticationPrincipal AuthenticatedUser user,
                                                                @Valid @RequestBody CreateDocumentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Document created.", documentService.create(user, request)));
    }

    /** Documents the caller owns or has been shared, most recently updated first. */
    @GetMapping
    public ApiResponse<PageResponse<DocumentSummaryResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                                   @PageableDefault(size = 20) Pageable pageable) {
        Pageable recentFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "updatedAt"));
        return ApiResponse.ok(null, documentService.listAccessible(user, recentFirst));
    }

    /** Every word of {@code q} must appear in the title or content; only documents the caller can open. */
    @GetMapping("/search")
    public ApiResponse<PageResponse<SearchResultResponse>> search(@AuthenticationPrincipal AuthenticatedUser user,
                                                                  @Valid @ModelAttribute SearchRequest request) {
        return ApiResponse.ok(null, searchService.search(user, request));
    }

    @GetMapping("/{documentId}")
    public ApiResponse<DocumentResponse> get(@AuthenticationPrincipal AuthenticatedUser user,
                                             @PathVariable UUID documentId) {
        return ApiResponse.ok(null, documentService.get(user, documentId));
    }

    @PutMapping("/{documentId}/content")
    public ApiResponse<DocumentResponse> updateContent(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @PathVariable UUID documentId,
                                                       @Valid @RequestBody UpdateContentRequest request) {
        return ApiResponse.ok("Content saved.", documentService.updateContent(user, documentId, request));
    }

    @PatchMapping("/{documentId}")
    public ApiResponse<DocumentResponse> rename(@AuthenticationPrincipal AuthenticatedUser user,
                                                @PathVariable UUID documentId,
                                                @Valid @RequestBody RenameDocumentRequest request) {
        return ApiResponse.ok("Document renamed.", documentService.rename(user, documentId, request));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable UUID documentId) {
        documentService.delete(user, documentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{documentId}/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal AuthenticatedUser user,
                                           @PathVariable UUID documentId) {
        DocumentService.Download file = documentService.download(user, documentId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        // The name is an ASCII slug, so no RFC 2047/5987 encoding is needed.
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .contentType(file.mediaType())
                .body(file.body());
    }
}
