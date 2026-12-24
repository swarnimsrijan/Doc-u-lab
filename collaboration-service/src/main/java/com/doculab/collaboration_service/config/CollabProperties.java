package com.doculab.collaboration_service.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "doculab")
public record CollabProperties(@NotNull @Valid Jwt jwt,
                               @NotNull Cors cors,
                               @NotNull @Valid DocumentService documentService,
                               @NotNull @Valid Collab collab) {

    /** Shared HS256 key (base64, at least 32 bytes) and issuer of user-service tokens. */
    public record Jwt(@NotBlank String secret, @NotBlank String issuer) {
    }

    /** Exact origins allowed to open a WebSocket (no wildcards). */
    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    /** Where documents are loaded from and saved to, with the caller's own token. */
    public record DocumentService(@NotBlank String baseUrl, @NotNull Duration timeout) {
    }

    /**
     * @param authTimeout         a socket that hasn't sent a valid auth message by then is closed
     * @param maxUpdateBytes      largest Yjs update (decoded) accepted from a client
     * @param maxAwarenessBytes   largest awareness (presence/cursor) payload
     * @param maxMembers          connections per document
     * @param compactAfterUpdates ask an editor for a compacted snapshot once the log is this long
     * @param accessRecheck       how often each member's access is re-checked with document-service
     * @param idleRoomTtl         how long an empty room stays in memory (it's also stored, so
     *                            unloading it loses nothing)
     * @param storedRoomTtl       how long a fully saved, unused room stays stored; a client offline
     *                            longer than this starts over from the saved text
     */
    public record Collab(@NotNull Duration authTimeout,
                         @Min(1024) int maxUpdateBytes,
                         @Min(256) int maxAwarenessBytes,
                         @Min(1) int maxMembers,
                         @Min(10) int compactAfterUpdates,
                         @NotNull Duration accessRecheck,
                         @NotNull Duration idleRoomTtl,
                         @NotNull Duration storedRoomTtl) {
    }
}
