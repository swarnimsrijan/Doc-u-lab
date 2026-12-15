package com.doculab.document_service.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import java.util.Date;
import java.util.UUID;

/** Mints tokens shaped like user-service's, signed with the test key. */
public final class TestTokens {

    private TestTokens() {}

    public static String access(UUID userId, String username, String role) {
        return token(userId, username, role, "ACCESS", TestProperties.ISSUER, 60_000);
    }

    public static String token(UUID userId, String username, String role, String type, String issuer, long ttlMillis) {
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .claim("type", type)
                .claim("role", role)
                .claim("username", username)
                .expiration(new Date(System.currentTimeMillis() + ttlMillis))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(TestProperties.SECRET)))
                .compact();
    }
}
