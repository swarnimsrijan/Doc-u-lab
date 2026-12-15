CREATE TABLE comments (
    comment_id     UUID          PRIMARY KEY,
    document_id    UUID          NOT NULL,
    -- NULL for a top-level comment; replies form a tree.
    parent_id      UUID          REFERENCES comments (comment_id) ON DELETE CASCADE,
    depth          INTEGER       NOT NULL,
    commenter_id   UUID          NOT NULL,
    comment_type   VARCHAR(20)   NOT NULL,
    -- Optional: a block/segment of the document, and who the comment is addressed to.
    segment_id     VARCHAR(100),
    target_user_id UUID,
    text           VARCHAR(5000),
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    -- Soft delete keeps the row so replies stay attached; text is cleared.
    deleted_at     TIMESTAMPTZ,
    CONSTRAINT ck_comments_type CHECK (comment_type IN ('BUG', 'CONFLICT', 'DOUBT', 'SUGGESTION')),
    CONSTRAINT ck_comments_text CHECK (deleted_at IS NOT NULL OR text IS NOT NULL)
);
CREATE INDEX ix_comments_document ON comments (document_id, created_at);
CREATE INDEX ix_comments_parent ON comments (parent_id);
