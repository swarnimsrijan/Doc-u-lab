package com.doculab.audit_service.service;

import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.dto.response.AuditEventResponse;
import com.doculab.audit_service.dto.response.PageResponse;

import java.util.UUID;

/** Reading the trail. Callers are admins (enforced by the controller). */
public interface AuditQueryService {

    PageResponse<AuditEventResponse> search(AuditQuery query);

    AuditEventResponse get(UUID eventId);
}
