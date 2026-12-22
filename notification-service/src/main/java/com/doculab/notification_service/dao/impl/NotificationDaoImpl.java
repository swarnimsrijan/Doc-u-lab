package com.doculab.notification_service.dao.impl;

import com.doculab.notification_service.dao.NotificationDao;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class NotificationDaoImpl implements NotificationDao {

    /** Newest first; the id breaks ties so pages are stable. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("notificationId"));

    private final NotificationRepository repository;

    @Override
    public boolean saveIfAbsent(Notification notification) {
        return repository.insertIfAbsent(notification) == 1;
    }

    @Override
    public Optional<Notification> find(UUID notificationId) {
        return repository.findById(notificationId);
    }

    @Override
    public Page<Notification> findForRecipient(UUID recipientId, boolean unreadOnly, int page, int size) {
        PageRequest request = PageRequest.of(page, size, NEWEST_FIRST);
        return unreadOnly
                ? repository.findByRecipientIdAndReadAtIsNull(recipientId, request)
                : repository.findByRecipientId(recipientId, request);
    }

    @Override
    public long countUnread(UUID recipientId) {
        return repository.countByRecipientIdAndReadAtIsNull(recipientId);
    }

    @Override
    public boolean belongsTo(UUID notificationId, UUID recipientId) {
        return repository.existsByNotificationIdAndRecipientId(notificationId, recipientId);
    }

    @Override
    public int markRead(UUID recipientId, Collection<UUID> ids, Instant at) {
        return ids.isEmpty() ? 0 : repository.markRead(recipientId, ids, at);
    }

    @Override
    public int markAllRead(UUID recipientId, Instant at) {
        return repository.markAllRead(recipientId, at);
    }
}
