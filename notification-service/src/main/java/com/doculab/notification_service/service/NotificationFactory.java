package com.doculab.notification_service.service;

import com.doculab.notification_service.dto.event.CommentPayload;
import com.doculab.notification_service.model.KnownDocument;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Builds notification drafts from events, so every handler fills the same fields the same way. */
@Component
public class NotificationFactory {

    /** Room for the 280-character excerpt plus an ellipsis; anything longer is cut. */
    static final int MAX_EXCERPT = 300;

    public Notification documentShared(UUID eventId, UUID recipientId, UUID actorId, UUID documentId,
                                       String documentTitle) {
        return Notification.builder()
                .sourceEventId(eventId)
                .recipientId(recipientId)
                .type(NotificationType.DOCUMENT_SHARED)
                .actorId(actorId)
                .documentId(documentId)
                .documentTitle(documentTitle)
                .build();
    }

    public Notification comment(NotificationType type, UUID eventId, UUID recipientId, CommentPayload comment,
                                KnownDocument document) {
        return Notification.builder()
                .sourceEventId(eventId)
                .recipientId(recipientId)
                .type(type)
                .actorId(comment.commenterId())
                .documentId(comment.documentId())
                .documentTitle(document == null ? null : document.getTitle())
                .commentId(comment.commentId())
                .excerpt(cut(comment.excerpt()))
                .build();
    }

    private static String cut(String excerpt) {
        if (excerpt == null || excerpt.length() <= MAX_EXCERPT) {
            return excerpt;
        }
        int end = Character.isHighSurrogate(excerpt.charAt(MAX_EXCERPT - 1)) ? MAX_EXCERPT - 1 : MAX_EXCERPT;
        return excerpt.substring(0, end);
    }
}
