-- Document titles can be 255 characters (document-service).
ALTER TABLE notifications ALTER COLUMN document_title TYPE VARCHAR(255);
-- Names are looked up when listing (events on different topics arrive in any order, and people
-- rename themselves), so they aren't copied in.
ALTER TABLE notifications DROP COLUMN actor_name;

-- Events already handled, so redeliveries are skipped. Purged after a retention period.
CREATE TABLE processed_events (
    event_id     UUID         PRIMARY KEY,
    topic        VARCHAR(200) NOT NULL,
    processed_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_processed_events_processed_at ON processed_events (processed_at);

-- Copy of user-service's directory (user.registered / user.updated): names for display and
-- @mention lookup, emails for mail. Not unique on username: events for different users can
-- arrive in any order, so a lookup that matches more than one user is treated as no match.
CREATE TABLE known_users (
    user_id    UUID         PRIMARY KEY,
    username   VARCHAR(25)  NOT NULL,
    email      VARCHAR(255) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_known_users_username_lower ON known_users (lower(username));

-- Copy of who can see each document (document.*), used to decide who may be notified.
CREATE TABLE known_documents (
    document_id UUID         PRIMARY KEY,
    owner_id    UUID         NOT NULL,
    title       VARCHAR(255),
    updated_at  TIMESTAMPTZ  NOT NULL
);
-- No foreign key: a share can arrive for a document created before this service existed.
CREATE TABLE document_members (
    document_id UUID        NOT NULL,
    user_id     UUID        NOT NULL,
    role        VARCHAR(20) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (document_id, user_id)
);
CREATE INDEX ix_document_members_user ON document_members (user_id);
