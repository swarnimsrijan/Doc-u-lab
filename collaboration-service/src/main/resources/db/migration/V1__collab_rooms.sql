-- Durable co-editing state, so neither an idle-room eviction nor a restart loses edits.
-- One row per document that has a live lineage; its update log (opaque Yjs updates, the first
-- entry a merged snapshot after compaction) is in collab_updates.

CREATE TABLE collab_rooms (
    document_id    UUID        PRIMARY KEY,
    -- Lineage id sent to clients as roomId. It only changes when the document was replaced
    -- outside the session (REST edit or version restore) and no stored edits were unsaved.
    room_id        UUID        NOT NULL,
    -- Text every client seeds its Yjs document from; fixed for the lineage's lifetime.
    base_content   TEXT        NOT NULL,
    seq            BIGINT      NOT NULL CHECK (seq >= 0),
    saved_seq      BIGINT      NOT NULL CHECK (saved_seq >= 0),
    saved_revision BIGINT      NOT NULL,
    saved_text     TEXT        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX collab_rooms_updated_at ON collab_rooms (updated_at);

CREATE TABLE collab_updates (
    document_id UUID   NOT NULL REFERENCES collab_rooms (document_id) ON DELETE CASCADE,
    seq         BIGINT NOT NULL CHECK (seq > 0),
    data        BYTEA  NOT NULL,
    PRIMARY KEY (document_id, seq)
);
