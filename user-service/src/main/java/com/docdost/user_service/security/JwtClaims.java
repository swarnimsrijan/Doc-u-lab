package com.docdost.user_service.security;

import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.enums.TokenType;

import java.util.UUID;

/** Verified contents of a token. */
public record JwtClaims(
        UUID userId,
        String email,
        String username,
        GlobalUserRoles role,
        TokenType type,
        int tokenVersion) {
}
