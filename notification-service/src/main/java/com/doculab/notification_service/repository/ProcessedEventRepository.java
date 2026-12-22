package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

    /** Returns 1 the first time an event is seen, 0 after. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO processed_events (event_id, topic, processed_at) VALUES (:id, :topic, :at)
            ON CONFLICT (event_id) DO NOTHING
            """)
    int insertIfAbsent(@Param("id") UUID eventId, @Param("topic") String topic, @Param("at") Instant at);

    @Modifying
    @Query("DELETE FROM ProcessedEvent e WHERE e.processedAt < :before")
    int deleteProcessedBefore(@Param("before") Instant before);
}
