package com.doculab.collaboration_service.security;

import java.time.Instant;
import java.util.UUID;

/**
 * Caller identity from a verified access token. The raw token is kept so the service can load and
 * save the document on the caller's behalf (document-service applies its own access rules); it is
 * never logged or sent to other clients.
 */
public record AuthenticatedUser(UUID userId, String username, String token, Instant expiresAt) {

    @Override
    public String toString() {
        return "AuthenticatedUser[userId=" + userId + ", username=" + username + "]";
    }
}
