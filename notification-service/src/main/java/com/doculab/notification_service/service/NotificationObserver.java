package com.doculab.notification_service.service;

import com.doculab.notification_service.model.Notification;

/**
 * Told about each new notification (observer), inside the transaction that stored it, so whatever
 * it records commits or rolls back with the notification. Not called for redeliveries.
 */
public interface NotificationObserver {

    void created(Notification notification);
}
