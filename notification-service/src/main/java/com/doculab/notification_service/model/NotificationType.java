package com.doculab.notification_service.model;

/** Why someone is notified. Stored by name, so only add values. */
public enum NotificationType {
    /** A document was shared with you, or your access changed. */
    DOCUMENT_SHARED,
    /** Someone commented on a document you own or collaborate on. */
    COMMENT_ADDED,
    /** Someone replied to your comment. */
    COMMENT_REPLY,
    /** Someone mentioned you with @username. */
    MENTION
}
