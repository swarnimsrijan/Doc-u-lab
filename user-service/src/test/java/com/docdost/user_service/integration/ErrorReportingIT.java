package com.docdost.user_service.integration;

import com.docdost.user_service.support.SentryStub;
import com.docdost.user_service.support.TestcontainersConfiguration;
import com.docdost.user_service.support.AuthClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import io.sentry.Sentry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Unexpected errors reach the Sentry DSN (GlitchTip); expected 4xx and credentials don't. */
@SpringBootTest(properties = "sentry.environment=it")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ErrorReportingIT.BoomController.class})
class ErrorReportingIT {

    static final SentryStub SENTRY = SentryStub.start();

    @DynamicPropertySource
    static void sentry(DynamicPropertyRegistry registry) {
        registry.add("sentry.dsn", SENTRY::dsn);
    }

    @AfterAll
    static void stop() {
        SENTRY.close();
    }

    /** Test-only endpoint; nested in a test class, so component scanning skips it. */
    @RestController
    static class BoomController {
        @GetMapping("/api/v1/test-only/boom")
        String boom() {
            throw new IllegalStateException("boom-from-error-reporting-it");
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    String bearer() throws Exception {
        String name = "sentry" + UUID.randomUUID().toString().substring(0, 8);
        return AuthClient.bearer(new AuthClient(mvc, json).register(name));
    }

    @Test
    void unexpectedErrorIsReportedWithoutCredentials() throws Exception {
        String bearer = bearer();
        mvc.perform(get("/api/v1/test-only/boom").header("Authorization", bearer)
                        .header("Cookie", "session=cookie-must-not-be-sent"))
                .andExpect(status().isInternalServerError());
        Sentry.flush(5000);

        String event = SENTRY.envelopes().stream()
                .filter(e -> e.contains("boom-from-error-reporting-it"))
                .findFirst().orElseThrow(() -> new AssertionError("no Sentry event; got " + SENTRY.envelopes().size()));
        assertThat(event).contains("IllegalStateException").contains("\"environment\":\"it\"");
        assertThat(event).doesNotContain(bearer.substring("Bearer ".length()))
                .doesNotContain("cookie-must-not-be-sent");
    }

    @Test
    void expectedClientErrorsAreNotReported() throws Exception {
        String bearer = bearer();
        Sentry.flush(5000);
        int before = SENTRY.envelopes().size();

        mvc.perform(get("/api/v1/test-only/does-not-exist").header("Authorization", bearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/test-only/boom")).andExpect(status().isUnauthorized());
        Sentry.flush(5000);

        assertThat(SENTRY.envelopes()).hasSize(before);
    }
}
