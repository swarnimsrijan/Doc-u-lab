package com.doculab.events;

/** Topic names, which are also the event types. Keep in sync with KafkaTopics.md. */
public final class EventTypes {

    public static final String USER_REGISTERED = "user.registered";
    public static final String USER_UPDATED = "user.updated";
    public static final String USER_BLOCKED = "user.blocked";
    public static final String USER_UNBLOCKED = "user.unblocked";
    public static final String USER_ROLE_UPDATED = "user.role.updated";

    public static final String DOCUMENT_CREATED = "document.created";
    public static final String DOCUMENT_UPDATED = "document.updated";
    public static final String DOCUMENT_SHARED = "document.shared";
    public static final String DOCUMENT_ACCESS_REVOKED = "document.access.revoked";
    public static final String DOCUMENT_DELETED = "document.deleted";

    public static final String COMMENT_CREATED = "comment.created";
    public static final String COMMENT_REPLIED = "comment.replied";

    /** Suffix of the dead-letter topic consumers use for messages they can't process. */
    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    private EventTypes() {
    }
}
