package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

/** Spring Data access to {@code notifications}. Only the DAO uses it. */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientId(UUID recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadAtIsNull(UUID recipientId, Pageable pageable);

    long countByRecipientIdAndReadAtIsNull(UUID recipientId);

    boolean existsByNotificationIdAndRecipientId(UUID notificationId, UUID recipientId);

    /** Inserts unless this event already notified this recipient; returns the rows inserted (0 or 1). */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO notifications (notification_id, recipient_id, type, actor_id, actor_name, document_id,
                                       document_title, comment_id, excerpt, source_event_id, created_at, read_at)
            VALUES (:#{#n.notificationId}, :#{#n.recipientId}, :#{#n.type.name()}, :#{#n.actorId}, :#{#n.actorName},
                    :#{#n.documentId}, :#{#n.documentTitle}, :#{#n.commentId}, :#{#n.excerpt},
                    :#{#n.sourceEventId}, :#{#n.createdAt}, NULL)
            ON CONFLICT (source_event_id, recipient_id) DO NOTHING
            """)
    int insertIfAbsent(@Param("n") Notification notification);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :at WHERE n.recipientId = :recipient AND n.readAt IS NULL "
            + "AND n.notificationId IN :ids")
    int markRead(@Param("recipient") UUID recipientId, @Param("ids") Collection<UUID> ids, @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :at WHERE n.recipientId = :recipient AND n.readAt IS NULL")
    int markAllRead(@Param("recipient") UUID recipientId, @Param("at") Instant at);
}
