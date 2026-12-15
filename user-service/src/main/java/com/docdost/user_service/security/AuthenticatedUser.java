package com.docdost.user_service.security;

import com.docdost.user_service.enums.GlobalUserRoles;

import java.util.UUID;

/** Principal placed in the security context for requests with a valid access token. */
public record AuthenticatedUser(UUID userId, String username, GlobalUserRoles role) {
}
