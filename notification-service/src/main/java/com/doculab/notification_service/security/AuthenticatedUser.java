package com.doculab.notification_service.security;

import java.util.UUID;

/** Caller identity taken from a verified access token. */
public record AuthenticatedUser(UUID userId, String username, boolean admin) {
}
