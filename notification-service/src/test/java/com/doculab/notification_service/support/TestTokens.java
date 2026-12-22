package com.doculab.notification_service.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/** Mints tokens shaped like user-service's, signed with the test key. */
public final class TestTokens {

    private TestTokens() {}

    public static String access(UUID userId, String username, String role) {
        return Jwts.builder()
                .issuer("doculab-user-service")
                .subject(userId.toString())
                .claim("type", "ACCESS")
                .claim("role", role)
                .claim("username", username)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor("doculab-test-only-signing-key-not-a-secret!!".getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
