package com.doculab.notification_service.dao;

import com.doculab.notification_service.model.Notification;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads and writes notifications. Every read and update is scoped to a recipient, so a caller can
 * only ever touch their own rows.
 */
public interface NotificationDao {

    /** Saves it unless its event already notified this recipient. True if it was saved. */
    boolean saveIfAbsent(Notification notification);

    Optional<Notification> find(UUID notificationId);

    /** Newest first. */
    Page<Notification> findForRecipient(UUID recipientId, boolean unreadOnly, int page, int size);

    long countUnread(UUID recipientId);

    boolean belongsTo(UUID notificationId, UUID recipientId);

    /** Marks the recipient's unread ones among {@code ids}; returns how many changed. */
    int markRead(UUID recipientId, Collection<UUID> ids, Instant at);

    int markAllRead(UUID recipientId, Instant at);
}
