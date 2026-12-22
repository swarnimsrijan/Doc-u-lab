package com.doculab.notification_service.service.email.impl;

import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.email.EmailContext;
import com.doculab.notification_service.service.email.EmailMessage;
import com.doculab.notification_service.service.email.EmailTemplate;
import com.doculab.notification_service.service.email.EmailText;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class SharedEmailTemplate implements EmailTemplate {

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.DOCUMENT_SHARED);
    }

    @Override
    public EmailMessage render(EmailContext c) {
        String actor = EmailText.clean(c.actorName(), "Someone");
        String title = EmailText.clean(c.notification().getDocumentTitle(), "a document");
        return EmailMessage.builder()
                .subject(actor + " shared \u201c" + title + "\u201d with you")
                .body("Hi " + EmailText.clean(c.recipientName(), "there") + ",\n\n"
                        + actor + " shared \u201c" + title + "\u201d with you on Doc-u-lab.\n\n"
                        + "Open it: " + c.documentLink() + "\n")
                .build();
    }
}
