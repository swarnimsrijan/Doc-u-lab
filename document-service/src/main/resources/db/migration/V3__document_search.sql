-- Full-text search over titles and content (GET /api/v1/documents/search).
-- 'simple' config: no stemming or stop words, so it works the same for any language and for code.
-- Only the first 200,000 characters of content are indexed: a tsvector is capped at 1 MB, and a
-- full 1 MiB document of distinct words would exceed it and make the save fail.
ALTER TABLE documents
    ADD COLUMN search_title tsvector GENERATED ALWAYS AS (to_tsvector('simple', title)) STORED;
ALTER TABLE document_content
    ADD COLUMN search_content tsvector GENERATED ALWAYS AS (to_tsvector('simple', left(content, 200000))) STORED;

CREATE INDEX ix_documents_search_title ON documents USING GIN (search_title);
CREATE INDEX ix_document_content_search ON document_content USING GIN (search_content);
