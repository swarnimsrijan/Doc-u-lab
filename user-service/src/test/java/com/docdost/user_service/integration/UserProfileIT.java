package com.docdost.user_service.integration;

import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.support.AuthClient;
import com.docdost.user_service.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static com.docdost.user_service.support.AuthClient.PASSWORD;
import static com.docdost.user_service.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class UserProfileIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    AuthClient auth;

    @BeforeEach
    void setUp() {
        users.deleteAll();
        auth = new AuthClient(mvc, json);
    }

    @Test
    void updateUsernameAndSeeItInMe() throws Exception {
        JsonNode alice = auth.register("alice");

        mvc.perform(put("/api/v1/users/me/username").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newUsername\":\"alice_renamed\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("alice_renamed"));
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.data.username").value("alice_renamed"));
    }

    @Test
    void cannotTakeSomeoneElsesUsername() throws Exception {
        JsonNode alice = auth.register("alice");
        auth.register("bob");

        mvc.perform(put("/api/v1/users/me/username").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newUsername\":\"BOB\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("USERNAME_ALREADY_USED"));
    }

    @Test
    void emailChangeNeedsCurrentPassword() throws Exception {
        JsonNode alice = auth.register("alice");

        mvc.perform(put("/api/v1/users/me/email").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("newEmail", "a2@example.com", "currentPassword", "wrong-one"))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("INCORRECT_PASSWORD"));

        mvc.perform(put("/api/v1/users/me/email").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("newEmail", "A2@Example.com", "currentPassword", PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value("a2@example.com"));

        assertThat(auth.login("a2@example.com", PASSWORD).path("success").asBoolean()).isTrue();
    }

    @Test
    void passwordChangeRevokesOldRefreshTokensAndOldPassword() throws Exception {
        JsonNode alice = auth.register("alice");
        String oldRefresh = alice.path("refreshToken").asText();

        mvc.perform(put("/api/v1/users/me/password").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("oldPassword", PASSWORD, "newPassword", "a-brand-new-pass"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", oldRefresh))))
                .andExpect(status().isUnauthorized());
        assertThat(auth.login("alice", PASSWORD).path("errorCode").asText()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(auth.login("alice", "a-brand-new-pass").path("success").asBoolean()).isTrue();
    }

    @Test
    void weakNewPasswordIsRejected() throws Exception {
        JsonNode alice = auth.register("alice");

        mvc.perform(put("/api/v1/users/me/password").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("oldPassword", PASSWORD, "newPassword", "short"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.newPassword").exists());
    }

    @Test
    void otherUsersAreVisibleWithoutTheirEmail() throws Exception {
        JsonNode alice = auth.register("alice");
        JsonNode bob = auth.register("bob");
        String bobId = bob.at("/user/userId").asText();

        mvc.perform(get("/api/v1/users/" + bobId).header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("bob"))
                .andExpect(jsonPath("$.data.email").doesNotExist());
        mvc.perform(get("/api/v1/users/lookup").param("identifier", "bob@example.com").header("Authorization", bearer(alice)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(bobId));
        mvc.perform(get("/api/v1/users/lookup").param("identifier", "nobody").header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileEndpointsNeedAToken() throws Exception {
        mvc.perform(put("/api/v1/users/me/username").contentType(MediaType.APPLICATION_JSON).content("{\"newUsername\":\"x_y_z\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/lookup").param("identifier", "x")).andExpect(status().isUnauthorized());
    }
}
