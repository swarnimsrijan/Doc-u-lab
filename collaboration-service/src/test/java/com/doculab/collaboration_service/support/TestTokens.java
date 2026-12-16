package com.doculab.collaboration_service.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import java.util.Date;
import java.util.UUID;

/** Mints tokens shaped like user-service's, signed with the test key. */
public final class TestTokens {

    public static final String SECRET = "ZG9jdWxhYi10ZXN0LW9ubHktc2lnbmluZy1rZXktbm90LWEtc2VjcmV0ISE=";
    public static final String ISSUER = "doculab-user-service";

    private TestTokens() {
    }

    public static String access(UUID userId, String username) {
        return token(userId, username, "ACCESS", ISSUER, 60_000);
    }

    public static String token(UUID userId, String username, String type, String issuer, long ttlMillis) {
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .claim("type", type)
                .claim("role", "USER")
                .claim("username", username)
                .expiration(new Date(System.currentTimeMillis() + ttlMillis))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .compact();
    }
}
