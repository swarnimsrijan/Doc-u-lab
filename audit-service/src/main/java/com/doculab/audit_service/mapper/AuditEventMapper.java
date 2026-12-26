package com.doculab.audit_service.mapper;

import com.doculab.audit_service.dto.response.AuditEventResponse;
import com.doculab.audit_service.model.AuditEvent;

public final class AuditEventMapper {

    private AuditEventMapper() {}

    public static AuditEventResponse toResponse(AuditEvent event) {
        return AuditEventResponse.builder()
                .eventId(event.getEventId())
                .type(event.getType())
                .version(event.getVersion())
                .occurredAt(event.getOccurredAt())
                .recordedAt(event.getRecordedAt())
                .actorId(event.getActorId())
                .documentId(event.getDocumentId())
                .userId(event.getUserId())
                .data(event.getData())
                .build();
    }
}
