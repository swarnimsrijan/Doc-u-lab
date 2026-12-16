package com.doculab.collaboration_service.security;

import com.doculab.collaboration_service.config.CollabProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Verifies access tokens issued by user-service. Never issues tokens itself. */
@Component
public class JwtVerifier {

    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey key;
    private final String issuer;

    public JwtVerifier(CollabProperties properties) {
        this.key = buildKey(properties.jwt().secret());
        this.issuer = properties.jwt().issuer();
    }

    private static SecretKey buildKey(String secret) {
        byte[] bytes;
        try {
            bytes = Decoders.BASE64.decode(secret);
        } catch (DecodingException e) {
            throw new IllegalStateException("doculab.jwt.secret (JWT_SECRET) must be base64-encoded");
        }
        if (bytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "doculab.jwt.secret (JWT_SECRET) must decode to at least " + MIN_KEY_BYTES + " bytes");
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    /** Returns the caller for a valid, unexpired ACCESS token; empty for anything else. */
    public Optional<AuthenticatedUser> verify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .require("type", "ACCESS")
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Instant expiresAt = claims.getExpiration() == null ? null : claims.getExpiration().toInstant();
            if (expiresAt == null) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedUser(
                    UUID.fromString(claims.getSubject()),
                    claims.get("username", String.class),
                    token,
                    expiresAt));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }
}
