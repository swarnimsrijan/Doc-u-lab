package com.doculab.collaboration_service.security;

import com.doculab.collaboration_service.config.CollabProperties;
import com.doculab.collaboration_service.support.TestTokens;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtVerifierTest {

    static CollabProperties props(String secret) {
        return new CollabProperties(
                new CollabProperties.Jwt(secret, TestTokens.ISSUER),
                new CollabProperties.Cors(List.of()),
                new CollabProperties.DocumentService("http://127.0.0.1:1", Duration.ofSeconds(1)),
                new CollabProperties.Collab(Duration.ofSeconds(5), 1 << 20, 16384, 50, 500,
                        Duration.ofSeconds(60), Duration.ofMinutes(10), Duration.ofDays(30)));
    }

    final JwtVerifier verifier = new JwtVerifier(props(TestTokens.SECRET));

    @Test
    void acceptsAValidAccessToken() {
        UUID id = UUID.randomUUID();
        AuthenticatedUser user = verifier.verify(TestTokens.access(id, "alice")).orElseThrow();
        assertThat(user.userId()).isEqualTo(id);
        assertThat(user.username()).isEqualTo("alice");
        assertThat(user.expiresAt()).isNotNull();
        assertThat(user.toString()).doesNotContain(user.token());
    }

    @Test
    void rejectsRefreshTokensWrongIssuerExpiredAndGarbage() {
        UUID id = UUID.randomUUID();
        assertThat(verifier.verify(TestTokens.token(id, "a", "REFRESH", TestTokens.ISSUER, 60_000))).isEmpty();
        assertThat(verifier.verify(TestTokens.token(id, "a", "ACCESS", "other", 60_000))).isEmpty();
        assertThat(verifier.verify(TestTokens.token(id, "a", "ACCESS", TestTokens.ISSUER, -1_000))).isEmpty();
        assertThat(verifier.verify("garbage")).isEmpty();
        assertThat(verifier.verify("")).isEmpty();
        assertThat(verifier.verify(null)).isEmpty();
    }

    @Test
    void rejectsTokensSignedWithAnotherKey() {
        JwtVerifier other = new JwtVerifier(props("b3RoZXIta2V5LXRoYXQtaXMtbG9uZy1lbm91Z2gtMzItYnl0ZXMh"));
        assertThat(other.verify(TestTokens.access(UUID.randomUUID(), "a"))).isEmpty();
    }

    @Test
    void refusesWeakOrNonBase64Keys() {
        assertThatThrownBy(() -> new JwtVerifier(props("c2hvcnQ="))).hasMessageContaining("at least 32 bytes");
        assertThatThrownBy(() -> new JwtVerifier(props("not base64 !!"))).hasMessageContaining("base64");
    }
}
