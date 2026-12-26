package com.doculab.audit_service.dao.impl;

import com.doculab.audit_service.dao.AuditEventDao;
import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.model.AuditEvent;
import com.doculab.audit_service.repository.AuditEventRepository;
import com.doculab.audit_service.repository.AuditEventSpecifications;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AuditEventDaoImpl implements AuditEventDao {

    /** Fixed order: newest first, event id breaking ties so pages are stable. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("eventId"));

    private final AuditEventRepository repository;
    private final ObjectMapper json;

    @Override
    public boolean append(AuditEvent event) {
        return repository.insertIfAbsent(event.getEventId(), event.getType(), event.getVersion(),
                event.getOccurredAt(), event.getRecordedAt(), event.getActorId(), event.getDocumentId(),
                event.getUserId(), toJson(event)) == 1;
    }

    @Override
    public Page<AuditEvent> search(AuditQuery query) {
        return repository.findAll(AuditEventSpecifications.matching(query),
                PageRequest.of(query.page(), query.size(), NEWEST_FIRST));
    }

    @Override
    public Optional<AuditEvent> find(UUID eventId) {
        return repository.findById(eventId);
    }

    private String toJson(AuditEvent event) {
        try {
            return json.writeValueAsString(event.getData());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("event data could not be written as JSON", e);
        }
    }
}
