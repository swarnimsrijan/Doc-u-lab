package com.doculab.notification_service.service.email;

import com.doculab.notification_service.model.Notification;
import lombok.Builder;

/** What a template may use: the notification and display names, never the comment excerpt. */
@Builder
public record EmailContext(Notification notification, String recipientName, String actorName, String documentLink) {
}
