-- One email per notification, sent by a background job with retries.
CREATE TABLE email_deliveries (
    delivery_id     UUID         PRIMARY KEY,
    notification_id UUID         NOT NULL UNIQUE REFERENCES notifications (notification_id) ON DELETE CASCADE,
    status          VARCHAR(20)  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    last_error      VARCHAR(300),
    created_at      TIMESTAMPTZ  NOT NULL,
    sent_at         TIMESTAMPTZ,
    CONSTRAINT ck_email_deliveries_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);
-- The job only reads due, pending rows.
CREATE INDEX ix_email_deliveries_due ON email_deliveries (next_attempt_at) WHERE status = 'PENDING';
