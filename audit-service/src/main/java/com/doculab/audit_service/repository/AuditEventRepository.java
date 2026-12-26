package com.doculab.audit_service.repository;

import com.doculab.audit_service.model.AuditEvent;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Insert and read only: no save/delete methods are exposed, matching the table's triggers. */
public interface AuditEventRepository extends Repository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

    /** @return 1 if stored, 0 if this event id was already recorded (a redelivery) */
    @Modifying
    @Query(value = """
            INSERT INTO audit_events (event_id, type, version, occurred_at, recorded_at, actor_id, document_id, user_id, data)
            VALUES (:eventId, :type, :version, :occurredAt, :recordedAt, :actorId, :documentId, :userId, CAST(:data AS jsonb))
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("eventId") UUID eventId, @Param("type") String type, @Param("version") int version,
                       @Param("occurredAt") Instant occurredAt, @Param("recordedAt") Instant recordedAt,
                       @Param("actorId") UUID actorId, @Param("documentId") UUID documentId,
                       @Param("userId") UUID userId, @Param("data") String data);

    Optional<AuditEvent> findById(UUID eventId);
}
