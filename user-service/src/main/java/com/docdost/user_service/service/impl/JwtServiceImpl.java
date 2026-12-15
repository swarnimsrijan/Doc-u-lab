package com.docdost.user_service.service.impl;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.config.JwtProperties;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.exceptions.types.InvalidTokenException;
import com.docdost.user_service.security.JwtClaims;
import com.docdost.user_service.service.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtServiceImpl implements JwtService {

    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtServiceImpl(JwtProperties properties) {
        this.properties = properties;
        this.key = buildKey(properties.secret());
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

    @Override
    public String generateAccessToken(User user) {
        return build(user, TokenType.ACCESS, properties.accessTokenTtl());
    }

    @Override
    public String generateRefreshToken(User user) {
        return build(user, TokenType.REFRESH, properties.refreshTokenTtl());
    }

    private String build(User user, TokenType type, Duration ttl) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(user.getUserId().toString())
                .claim(Constants.JWT_CLAIM_TOKEN_TYPE, type.name())
                .claim(Constants.JWT_CLAIM_ROLE, user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)));
        if (type == TokenType.ACCESS) {
            builder.claim(Constants.JWT_CLAIM_EMAIL, user.getEmail())
                    .claim(Constants.JWT_CLAIM_USERNAME, user.getUsername());
        } else {
            builder.claim(Constants.JWT_CLAIM_TOKEN_VERSION, user.getTokenVersion());
        }
        return builder.signWith(key, Jwts.SIG.HS256).compact();
    }

    @Override
    public JwtClaims parse(String token, TokenType expectedType) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            TokenType type = TokenType.valueOf(claims.get(Constants.JWT_CLAIM_TOKEN_TYPE, String.class));
            if (type != expectedType) {
                throw new InvalidTokenException();
            }
            Integer version = claims.get(Constants.JWT_CLAIM_TOKEN_VERSION, Integer.class);
            return new JwtClaims(
                    UUID.fromString(claims.getSubject()),
                    claims.get(Constants.JWT_CLAIM_EMAIL, String.class),
                    claims.get(Constants.JWT_CLAIM_USERNAME, String.class),
                    GlobalUserRoles.valueOf(claims.get(Constants.JWT_CLAIM_ROLE, String.class)),
                    type,
                    version == null ? 0 : version);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            // Covers bad signature, expiry, wrong issuer, malformed token and missing/garbled claims.
            throw new InvalidTokenException();
        }
    }

    @Override
    public Duration accessTokenTtl() {
        return properties.accessTokenTtl();
    }
}
