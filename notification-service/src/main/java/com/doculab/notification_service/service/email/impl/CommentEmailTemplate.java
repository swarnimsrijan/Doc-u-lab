package com.doculab.notification_service.service.email.impl;

import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.email.EmailContext;
import com.doculab.notification_service.service.email.EmailMessage;
import com.doculab.notification_service.service.email.EmailTemplate;
import com.doculab.notification_service.service.email.EmailText;
import org.springframework.stereotype.Component;

import java.util.Set;

/** The comment's text stays in the app: emails say what happened and link to it. */
@Component
public class CommentEmailTemplate implements EmailTemplate {

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.COMMENT_ADDED, NotificationType.COMMENT_REPLY, NotificationType.MENTION);
    }

    @Override
    public EmailMessage render(EmailContext c) {
        String actor = EmailText.clean(c.actorName(), "Someone");
        String title = EmailText.clean(c.notification().getDocumentTitle(), "a document");
        String what = switch (c.notification().getType()) {
            case MENTION -> "mentioned you in a comment on";
            case COMMENT_REPLY -> "replied to your comment on";
            default -> "commented on";
        };
        return EmailMessage.builder()
                .subject(actor + " " + what + " \u201c" + title + "\u201d")
                .body("Hi " + EmailText.clean(c.recipientName(), "there") + ",\n\n"
                        + actor + " " + what + " \u201c" + title + "\u201d on Doc-u-lab.\n\n"
                        + "Read it: " + c.documentLink() + "\n")
                .build();
    }
}
