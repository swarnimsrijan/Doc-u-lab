package com.doculab.notification_service.service.email;

/** Sends an email (adapter over the SMTP client). Throws if the server refuses or can't be reached. */
public interface MailGateway {

    void send(EmailMessage message);
}
