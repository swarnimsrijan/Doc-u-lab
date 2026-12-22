package com.doculab.notification_service.service.email;

import lombok.Builder;

/** A plain-text email ready to send. */
@Builder(toBuilder = true)
public record EmailMessage(String to, String subject, String body) {

    @Override
    public String toString() {
        return "EmailMessage[subject=" + subject + "]"; // no address or body in logs
    }
}
