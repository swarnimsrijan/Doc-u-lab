package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.config.EmailProperties;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.service.EmailDeliveryService;
import com.doculab.notification_service.service.NotificationObserver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Queues an email for every new notification, when email is on. */
@Component
@RequiredArgsConstructor
public class EmailNotificationObserver implements NotificationObserver {

    private final EmailDeliveryService emails;
    private final EmailProperties properties;

    @Override
    public void created(Notification notification) {
        if (properties.enabled()) {
            emails.enqueue(notification);
        }
    }
}
