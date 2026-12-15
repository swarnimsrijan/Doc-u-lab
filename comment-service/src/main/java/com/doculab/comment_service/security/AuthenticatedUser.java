package com.doculab.comment_service.security;

import java.util.UUID;

/**
 * Caller identity taken from a verified access token. The raw token is kept so the service can
 * ask document-service about the caller's access on their behalf; it is never logged.
 */
public record AuthenticatedUser(UUID userId, String username, boolean admin, String token) {
    @Override
    public String toString() {
        return "AuthenticatedUser[userId=" + userId + ", username=" + username + ", admin=" + admin + "]";
    }
}
