package com.doculab.audit_service.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Builder
public record AuditEventResponse(UUID eventId, String type, int version, Instant occurredAt, Instant recordedAt,
                                 UUID actorId, UUID documentId, UUID userId, Map<String, Object> data) {
}
