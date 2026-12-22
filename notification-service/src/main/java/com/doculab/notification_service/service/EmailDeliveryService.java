package com.doculab.notification_service.service;

import com.doculab.notification_service.model.Notification;

/** Emails for notifications: queued with the notification, sent later by a job with retries. */
public interface EmailDeliveryService {

    /** Queues the email for a new notification (call inside its transaction). */
    void enqueue(Notification notification);

    /** Sends the due emails, one batch; returns how many were sent. */
    int sendDue();
}
