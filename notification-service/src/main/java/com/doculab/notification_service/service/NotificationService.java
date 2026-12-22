package com.doculab.notification_service.service;

import com.doculab.notification_service.dto.request.MarkReadRequest;
import com.doculab.notification_service.dto.request.NotificationQuery;
import com.doculab.notification_service.dto.response.MarkReadResponse;
import com.doculab.notification_service.dto.response.NotificationResponse;
import com.doculab.notification_service.dto.response.PageResponse;
import com.doculab.notification_service.dto.response.UnreadCountResponse;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.security.AuthenticatedUser;

import java.util.UUID;

/** In-app notifications. Callers only ever see and change their own. */
public interface NotificationService {

    /**
     * Stores a notification built by an event handler; the id and creation time are assigned here.
     * Returns false if its event already notified that recipient (a redelivery).
     */
    boolean record(Notification notification);

    PageResponse<NotificationResponse> list(AuthenticatedUser user, NotificationQuery query);

    UnreadCountResponse unreadCount(AuthenticatedUser user);

    /** Not found if it isn't the caller's. Marking a read one again is fine. */
    MarkReadResponse markRead(AuthenticatedUser user, UUID notificationId);

    MarkReadResponse markRead(AuthenticatedUser user, MarkReadRequest request);

    MarkReadResponse markAllRead(AuthenticatedUser user);
}
