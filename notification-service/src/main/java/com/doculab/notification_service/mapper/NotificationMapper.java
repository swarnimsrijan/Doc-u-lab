package com.doculab.notification_service.mapper;

import com.doculab.notification_service.dto.response.NotificationResponse;
import com.doculab.notification_service.model.Notification;

public final class NotificationMapper {

    private NotificationMapper() {}

    /** {@code actorName} is the actor's current username, or null if unknown. */
    public static NotificationResponse toResponse(Notification n, String actorName) {
        return NotificationResponse.builder()
                .notificationId(n.getNotificationId())
                .type(n.getType())
                .actorId(n.getActorId())
                .actorName(actorName)
                .documentId(n.getDocumentId())
                .documentTitle(n.getDocumentTitle())
                .commentId(n.getCommentId())
                .excerpt(n.getExcerpt())
                .createdAt(n.getCreatedAt())
                .read(n.isRead())
                .build();
    }
}
