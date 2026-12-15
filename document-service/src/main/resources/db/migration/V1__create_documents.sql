CREATE TABLE documents (
    document_id     UUID         PRIMARY KEY,
    owner_id        UUID         NOT NULL,
    title           VARCHAR(255) NOT NULL,
    document_type   VARCHAR(20)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    -- Number of the latest published version; 0 until the first publish.
    current_version INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    -- Soft delete: rows with deleted_at set are invisible to the API.
    deleted_at      TIMESTAMPTZ
);
CREATE INDEX ix_documents_owner ON documents (owner_id) WHERE deleted_at IS NULL;

-- Working copy that editors change; revision drives optimistic concurrency.
CREATE TABLE document_content (
    document_id  UUID        PRIMARY KEY REFERENCES documents (document_id) ON DELETE CASCADE,
    content      TEXT        NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    revision     BIGINT      NOT NULL,
    updated_by   UUID        NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL
);

-- Shares. The owner is documents.owner_id and never appears here.
CREATE TABLE document_permissions (
    permission_id UUID        PRIMARY KEY,
    document_id   UUID        NOT NULL REFERENCES documents (document_id) ON DELETE CASCADE,
    user_id       UUID        NOT NULL,
    role          VARCHAR(20) NOT NULL,
    granted_by    UUID        NOT NULL,
    granted_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT ux_document_permissions UNIQUE (document_id, user_id),
    CONSTRAINT ck_document_permissions_role CHECK (role IN ('EDITOR', 'READER'))
);
CREATE INDEX ix_document_permissions_user ON document_permissions (user_id);

-- Immutable published snapshots.
CREATE TABLE document_versions (
    version_id     UUID         PRIMARY KEY,
    document_id    UUID         NOT NULL REFERENCES documents (document_id) ON DELETE CASCADE,
    version_number INTEGER      NOT NULL,
    title          VARCHAR(255) NOT NULL,
    content        TEXT         NOT NULL,
    content_hash   VARCHAR(64)  NOT NULL,
    published_by   UUID         NOT NULL,
    published_at   TIMESTAMPTZ  NOT NULL,
    change_summary VARCHAR(500),
    CONSTRAINT ux_document_versions UNIQUE (document_id, version_number)
);
