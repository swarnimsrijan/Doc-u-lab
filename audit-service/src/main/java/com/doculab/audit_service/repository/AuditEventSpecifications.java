package com.doculab.audit_service.repository;

import com.doculab.audit_service.dto.request.AuditQuery;
import com.doculab.audit_service.model.AuditEvent;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/** Turns the optional filters of an {@link AuditQuery} into one WHERE clause. */
public final class AuditEventSpecifications {

    private AuditEventSpecifications() {}

    public static Specification<AuditEvent> matching(AuditQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (query.type() != null) where.add(cb.equal(root.get("type"), query.type()));
            if (query.actorId() != null) where.add(cb.equal(root.get("actorId"), query.actorId()));
            if (query.documentId() != null) where.add(cb.equal(root.get("documentId"), query.documentId()));
            if (query.userId() != null) where.add(cb.equal(root.get("userId"), query.userId()));
            if (query.from() != null) where.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), query.from()));
            if (query.to() != null) where.add(cb.lessThan(root.get("occurredAt"), query.to()));
            return cb.and(where.toArray(Predicate[]::new));
        };
    }
}
