-- Append-only record of every Doc-u-lab event (contract in KafkaTopics.md), for admins.
CREATE TABLE audit_events (
    event_id     UUID         PRIMARY KEY,                 -- from the envelope; redeliveries are dropped
    type         VARCHAR(100) NOT NULL,                    -- the topic, e.g. document.shared
    version      INT          NOT NULL,
    occurred_at  TIMESTAMPTZ  NOT NULL,                    -- when the producer made the change
    recorded_at  TIMESTAMPTZ  NOT NULL,                    -- when this service stored it
    actor_id     UUID,                                     -- who did it (null for system events)
    document_id  UUID,                                     -- data.documentId, if any
    user_id      UUID,                                     -- data.userId (the account acted on), if any
    data         JSONB        NOT NULL                     -- event data minus redacted fields
);

CREATE INDEX idx_audit_events_occurred ON audit_events (occurred_at DESC, event_id DESC);
CREATE INDEX idx_audit_events_actor ON audit_events (actor_id, occurred_at DESC);
CREATE INDEX idx_audit_events_document ON audit_events (document_id, occurred_at DESC);
CREATE INDEX idx_audit_events_user ON audit_events (user_id, occurred_at DESC);
CREATE INDEX idx_audit_events_type ON audit_events (type, occurred_at DESC);

-- Rows can be added, never changed or removed, whatever the application does.
CREATE FUNCTION audit_events_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only (% refused)', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_events_no_update_or_delete
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_append_only();

CREATE TRIGGER audit_events_no_truncate
    BEFORE TRUNCATE ON audit_events
    FOR EACH STATEMENT EXECUTE FUNCTION audit_events_append_only();
