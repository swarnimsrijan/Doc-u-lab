package com.doculab.collaboration_service.client;

import java.util.UUID;

/** document-service, called with the end user's own token so its access rules apply unchanged. */
public interface DocumentClient {

    /** The working copy and the caller's access. */
    record DocumentState(String content, long revision, AccessLevel access) {
    }

    /** Outcome of saving the working copy. */
    sealed interface SaveResult {
        record Saved(long revision) implements SaveResult {
        }

        /** Someone saved outside this session (REST); {@code currentRevision} is the latest. */
        record Conflict(long currentRevision) implements SaveResult {
        }

        /** The text doesn't parse as the document's type yet (e.g. half-typed JSON), or is too large. */
        record Rejected(String errorCode, String message) implements SaveResult {
        }

        /** The caller's token has expired; they need to send a fresh one. */
        record Unauthorized() implements SaveResult {
        }

        /** The caller lost edit access (403) or the document is gone (404). */
        record NoAccess(boolean documentGone) implements SaveResult {
        }

        record Unavailable() implements SaveResult {
        }
    }

    /**
     * @throws DocumentAccessDeniedException    no access (404/403) or invalid token (401)
     * @throws DocumentServiceUnavailableException document-service couldn't answer
     */
    DocumentState load(UUID documentId, String token);

    SaveResult save(UUID documentId, String token, String content, long baseRevision);
}
