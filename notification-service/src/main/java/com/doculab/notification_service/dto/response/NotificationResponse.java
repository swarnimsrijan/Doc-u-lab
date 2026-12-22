package com.doculab.notification_service.dto.response;

import com.doculab.notification_service.model.NotificationType;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record NotificationResponse(UUID notificationId, NotificationType type, UUID actorId, String actorName,
                                   UUID documentId, String documentTitle, UUID commentId, String excerpt,
                                   Instant createdAt, boolean read) {
}
