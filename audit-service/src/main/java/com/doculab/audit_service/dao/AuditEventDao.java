package com.doculab.audit_service.dao;

import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.model.AuditEvent;
import org.springframework.data.domain.Page;

import java.util.Optional;
import java.util.UUID;

/** Storage of the trail. Append and read; there is deliberately no update or delete. */
public interface AuditEventDao {

    /** @return false if the event was already recorded */
    boolean append(AuditEvent event);

    /** Newest first. */
    Page<AuditEvent> search(AuditQuery query);

    Optional<AuditEvent> find(UUID eventId);
}
