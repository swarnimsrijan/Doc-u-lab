-- Outbox for doculab-events. Copy into the service's own Flyway migrations (each service has
-- its own database and migration history).
CREATE TABLE outbox_events (
    seq          BIGSERIAL    PRIMARY KEY,
    event_id     UUID         NOT NULL UNIQUE,
    topic        VARCHAR(200) NOT NULL,
    event_key    VARCHAR(200) NOT NULL,
    payload      TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ,
    attempts     INTEGER      NOT NULL DEFAULT 0,
    last_error   VARCHAR(500)
);
-- The relay only reads unpublished rows, oldest first.
CREATE INDEX ix_outbox_events_pending ON outbox_events (seq) WHERE published_at IS NULL;
