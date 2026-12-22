package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.EmailDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EmailDeliveryRepository extends JpaRepository<EmailDelivery, UUID> {

    /** Locks due rows; rows another instance holds are skipped, so two senders never share one. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM email_deliveries
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """)
    List<EmailDelivery> lockDue(@Param("now") Instant now, @Param("limit") int limit);
}
