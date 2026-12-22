package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.dao.NotificationDao;
import com.doculab.notification_service.dto.request.MarkReadRequest;
import com.doculab.notification_service.dto.request.NotificationQuery;
import com.doculab.notification_service.dto.response.MarkReadResponse;
import com.doculab.notification_service.dto.response.NotificationResponse;
import com.doculab.notification_service.dto.response.PageResponse;
import com.doculab.notification_service.dto.response.UnreadCountResponse;
import com.doculab.notification_service.exceptions.Errors;
import com.doculab.notification_service.mapper.NotificationMapper;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.security.AuthenticatedUser;
import com.doculab.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationDao notifications;
    private final Clock clock;

    @Override
    @Transactional
    public boolean record(Notification notification) {
        Objects.requireNonNull(notification.getRecipientId(), "recipientId");
        Objects.requireNonNull(notification.getType(), "type");
        Objects.requireNonNull(notification.getSourceEventId(), "sourceEventId");
        return notifications.saveIfAbsent(notification.toBuilder()
                .notificationId(UUID.randomUUID())
                .createdAt(clock.instant())
                .readAt(null)
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(AuthenticatedUser user, NotificationQuery query) {
        return PageResponse.of(notifications
                .findForRecipient(user.userId(), query.unreadOnly(), query.page(), query.size())
                .map(NotificationMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(AuthenticatedUser user) {
        return UnreadCountResponse.builder().unread(notifications.countUnread(user.userId())).build();
    }

    @Override
    @Transactional
    public MarkReadResponse markRead(AuthenticatedUser user, UUID notificationId) {
        if (!notifications.belongsTo(notificationId, user.userId())) {
            throw Errors.notificationNotFound();
        }
        return marked(user, notifications.markRead(user.userId(), List.of(notificationId), now()));
    }

    @Override
    @Transactional
    public MarkReadResponse markRead(AuthenticatedUser user, MarkReadRequest request) {
        return marked(user, notifications.markRead(user.userId(), new LinkedHashSet<>(request.ids()), now()));
    }

    @Override
    @Transactional
    public MarkReadResponse markAllRead(AuthenticatedUser user) {
        return marked(user, notifications.markAllRead(user.userId(), now()));
    }

    private MarkReadResponse marked(AuthenticatedUser user, int count) {
        return MarkReadResponse.builder().marked(count).unread(notifications.countUnread(user.userId())).build();
    }

    private Instant now() {
        return clock.instant();
    }
}
