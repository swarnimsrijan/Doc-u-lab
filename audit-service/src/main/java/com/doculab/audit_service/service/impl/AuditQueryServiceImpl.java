package com.doculab.audit_service.service.impl;

import com.doculab.audit_service.dao.AuditEventDao;
import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.dto.response.AuditEventResponse;
import com.doculab.audit_service.dto.response.PageResponse;
import com.doculab.audit_service.exceptions.Errors;
import com.doculab.audit_service.mapper.AuditEventMapper;
import com.doculab.audit_service.service.AuditQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditQueryServiceImpl implements AuditQueryService {

    private final AuditEventDao dao;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> search(AuditQuery query) {
        return PageResponse.of(dao.search(query).map(AuditEventMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public AuditEventResponse get(UUID eventId) {
        return dao.find(eventId).map(AuditEventMapper::toResponse).orElseThrow(Errors::auditEventNotFound);
    }
}
