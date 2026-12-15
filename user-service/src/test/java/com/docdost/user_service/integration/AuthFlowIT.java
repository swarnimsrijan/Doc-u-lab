package com.docdost.user_service.integration;

import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AuthFlowIT {

    private static final String PASSWORD = "correct-horse-battery";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    @Test
    void registerThenCallProtectedEndpointWithAccessToken() throws Exception {
        JsonNode body = register("Alice@Example.com", "alice").andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andExpect(jsonPath("$.data.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.user.role").value("USER"))
                .andExpect(jsonPath("$.data.user.password").doesNotExist())
                .andReturn().getResponse().getContentAsString().transform(this::read);

        String access = body.at("/data/accessToken").asText();
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("alice"))
                .andExpect(jsonPath("$.data.userId").value(body.at("/data/user/userId").asText()));
    }

    @Test
    void passwordIsStoredAsBcryptHash() throws Exception {
        register("bob@example.com", "bob").andExpect(status().isCreated());

        String stored = jdbc.queryForObject("SELECT password FROM users WHERE username = 'bob'", String.class);
        assertThat(stored).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void loginWithEmailOrUsername() throws Exception {
        register("carol@example.com", "Carol").andExpect(status().isCreated());

        login("CAROL@example.com", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.username").value("Carol"));
        login("carol", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownUserGiveTheSame401() throws Exception {
        register("dave@example.com", "dave").andExpect(status().isCreated());

        login("dave", "not-the-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        login("nobody", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void blockedUserGets403OnLogin() throws Exception {
        register("erin@example.com", "erin").andExpect(status().isCreated());
        jdbc.update("UPDATE users SET blocked = TRUE WHERE username = 'erin'");

        login("erin", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("USER_BLOCKED"));
    }

    @Test
    void duplicateEmailOrUsernameIsRejected() throws Exception {
        register("frank@example.com", "frank").andExpect(status().isCreated());

        register("FRANK@example.com", "frank2").andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_USED"));
        register("other@example.com", "FRANK").andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("USERNAME_ALREADY_USED"));
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void databaseEnforcesCaseInsensitiveUsernameUniqueness() {
        jdbc.update("INSERT INTO users (user_id, email_id, username, password, user_role, created_at, updated_at) "
                + "VALUES (gen_random_uuid(), 'g1@example.com', 'grace', 'x', 'USER', now(), now())");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (user_id, email_id, username, password, user_role, created_at, updated_at) "
                        + "VALUES (gen_random_uuid(), 'g2@example.com', 'GRACE', 'x', 'USER', now(), now())"))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void invalidRegistrationReturnsFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "not-an-email", "username", "a!", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        assertThat(users.count()).isZero();
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));
    }

    @Test
    void refreshIssuesWorkingTokensAndRevokedVersionIsRejected() throws Exception {
        JsonNode body = read(register("heidi@example.com", "heidi").andReturn().getResponse().getContentAsString());
        String refresh = body.at("/data/refreshToken").asText();

        String newAccess = read(refresh(refresh).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .at("/data/accessToken").asText();
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + newAccess)).andExpect(status().isOk());

        // Bumping the version (as a password change or block will) revokes earlier refresh tokens.
        jdbc.update("UPDATE users SET token_version = token_version + 1 WHERE username = 'heidi'");
        refresh(refresh).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));
    }

    @Test
    void accessTokenCannotBeUsedToRefresh() throws Exception {
        String access = read(register("ivan@example.com", "ivan").andReturn().getResponse().getContentAsString())
                .at("/data/accessToken").asText();

        refresh(access).andExpect(status().isUnauthorized());
    }

    @Test
    void usernameAvailability() throws Exception {
        register("judy@example.com", "judy").andExpect(status().isCreated());

        mvc.perform(get("/api/v1/auth/username-availability").param("username", "JUDY"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(false));
        mvc.perform(get("/api/v1/auth/username-availability").param("username", "someone_new"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.available").value(true));
    }

    private ResultActions register(String email, String username) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "username", username, "password", PASSWORD))));
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", identifier, "password", password))));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", token))));
    }

    private JsonNode read(String content) {
        try {
            return json.readTree(content);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
