package com.doculab.notification_service.service.email;

import com.doculab.notification_service.model.NotificationType;

import java.util.Set;

/** Subject and text for some notification types (strategy). */
public interface EmailTemplate {

    Set<NotificationType> types();

    /** Subject and body only; the sender fills in the address. */
    EmailMessage render(EmailContext context);
}
