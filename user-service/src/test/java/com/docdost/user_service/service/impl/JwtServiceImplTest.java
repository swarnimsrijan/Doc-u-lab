package com.docdost.user_service.service.impl;

import com.docdost.user_service.config.JwtProperties;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.exceptions.types.InvalidTokenException;
import com.docdost.user_service.security.JwtClaims;
import com.docdost.user_service.support.TestUsers;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceImplTest {

    private static final String KEY_TEXT = "unit-test-signing-key-at-least-32-bytes-long";
    private static final String SECRET = Base64.getEncoder().encodeToString(KEY_TEXT.getBytes(StandardCharsets.UTF_8));

    private final JwtServiceImpl jwt = service(SECRET, Duration.ofMinutes(15));
    private final User user = TestUsers.user("alice", "alice@example.com");

    private static JwtServiceImpl service(String secret, Duration accessTtl) {
        return new JwtServiceImpl(new JwtProperties(secret, "test-issuer", accessTtl, Duration.ofDays(7)));
    }

    @Test
    void accessTokenRoundTripsUserClaims() {
        JwtClaims claims = jwt.parse(jwt.generateAccessToken(user), TokenType.ACCESS);

        assertThat(claims.userId()).isEqualTo(user.getUserId());
        assertThat(claims.email()).isEqualTo("alice@example.com");
        assertThat(claims.username()).isEqualTo("alice");
        assertThat(claims.role()).isEqualTo(GlobalUserRoles.USER);
        assertThat(claims.type()).isEqualTo(TokenType.ACCESS);
    }

    @Test
    void refreshTokenCarriesTokenVersionButNoProfileData() {
        user.setTokenVersion(3);

        JwtClaims claims = jwt.parse(jwt.generateRefreshToken(user), TokenType.REFRESH);

        assertThat(claims.tokenVersion()).isEqualTo(3);
        assertThat(claims.email()).isNull();
    }

    @Test
    void tokenOfTheWrongTypeIsRejected() {
        String refresh = jwt.generateRefreshToken(user);
        String access = jwt.generateAccessToken(user);

        assertThatThrownBy(() -> jwt.parse(refresh, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> jwt.parse(access, TokenType.REFRESH)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtServiceImpl expired = service(SECRET, Duration.ofSeconds(-5));

        assertThatThrownBy(() -> expired.parse(expired.generateAccessToken(user), TokenType.ACCESS))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String otherSecret = Base64.getEncoder().encodeToString(
                "a-completely-different-signing-key-32-bytes".getBytes(StandardCharsets.UTF_8));
        String foreign = service(otherSecret, Duration.ofMinutes(5)).generateAccessToken(user);

        assertThatThrownBy(() -> jwt.parse(foreign, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwt.generateAccessToken(user);
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("aaa") ? "bbb" : "aaa");

        assertThatThrownBy(() -> jwt.parse(tampered, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String token = Jwts.builder()
                .issuer("someone-else")
                .subject(user.getUserId().toString())
                .claim("type", "ACCESS")
                .claim("role", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(KEY_TEXT.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThatThrownBy(() -> jwt.parse(token, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void unsignedTokenIsRejected() {
        String unsigned = Jwts.builder()
                .issuer("test-issuer")
                .subject(user.getUserId().toString())
                .claim("type", "ACCESS")
                .claim("role", "ADMIN")
                .compact();

        assertThatThrownBy(() -> jwt.parse(unsigned, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void garbageAndBlankTokensAreRejected() {
        assertThatThrownBy(() -> jwt.parse("not-a-jwt", TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> jwt.parse(" ", TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> jwt.parse(null, TokenType.ACCESS)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void shortOrNonBase64SecretFailsAtStartup() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service(shortSecret, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("at least 32 bytes");
        assertThatThrownBy(() -> service("${JWT_SECRET}", Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("base64");
    }
}
