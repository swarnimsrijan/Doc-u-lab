CREATE TABLE notifications (
    notification_id UUID         PRIMARY KEY,
    recipient_id    UUID         NOT NULL,
    type            VARCHAR(40)  NOT NULL,
    actor_id        UUID,
    actor_name      VARCHAR(25),
    document_id     UUID,
    document_title  VARCHAR(200),
    comment_id      UUID,
    excerpt         VARCHAR(300),
    source_event_id UUID         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    read_at         TIMESTAMPTZ,
    -- An event notifies each recipient at most once, however often it is delivered.
    CONSTRAINT uq_notifications_event_recipient UNIQUE (source_event_id, recipient_id),
    CONSTRAINT ck_notifications_type CHECK (type IN ('DOCUMENT_SHARED', 'COMMENT_ADDED', 'COMMENT_REPLY', 'MENTION'))
);
-- Newest first per recipient, and a cheap unread count.
CREATE INDEX ix_notifications_recipient_created ON notifications (recipient_id, created_at DESC, notification_id DESC);
CREATE INDEX ix_notifications_recipient_unread ON notifications (recipient_id) WHERE read_at IS NULL;
