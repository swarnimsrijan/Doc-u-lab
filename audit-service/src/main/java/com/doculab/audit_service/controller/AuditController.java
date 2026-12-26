package com.doculab.audit_service.controller;

import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.dto.response.ApiResponse;
import com.doculab.audit_service.dto.response.AuditEventResponse;
import com.doculab.audit_service.dto.response.PageResponse;
import com.doculab.audit_service.service.AuditQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** The audit trail, read-only and for admins only. */
@RestController
@RequestMapping("/api/v1/audit/events")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {

    private final AuditQueryService auditQueryService;

    /** Newest first. Filters: type, actorId, documentId, userId, from, to (ISO-8601); page from 0, size 1-100. */
    @GetMapping
    public ApiResponse<PageResponse<AuditEventResponse>> search(@Valid @ModelAttribute AuditQuery query) {
        return ApiResponse.ok(null, auditQueryService.search(query));
    }

    @GetMapping("/{eventId}")
    public ApiResponse<AuditEventResponse> get(@PathVariable UUID eventId) {
        return ApiResponse.ok(null, auditQueryService.get(eventId));
    }
}
