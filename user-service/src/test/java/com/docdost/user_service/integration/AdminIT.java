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
import org.springframework.test.context.TestPropertySource;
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
@TestPropertySource(properties = "doculab.admin.emails=root@example.com")
class AdminIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    AuthClient auth;
    JsonNode root;
    JsonNode bob;

    @BeforeEach
    void setUp() throws Exception {
        users.deleteAll();
        auth = new AuthClient(mvc, json);
        root = auth.register("root");
        bob = auth.register("bob");
    }

    @Test
    void bootstrapEmailRegistersAsAdmin() {
        assertThat(root.at("/user/role").asText()).isEqualTo("ADMIN");
        assertThat(bob.at("/user/role").asText()).isEqualTo("USER");
    }

    @Test
    void nonAdminGets403OnEveryAdminEndpoint() throws Exception {
        String id = root.at("/user/userId").asText();

        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/admin/users/" + id + "/block").header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/admin/users/" + id + "/role").header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsUsersNewestFirstAndSortCannotBeChosen() throws Exception {
        mvc.perform(get("/api/v1/admin/users").param("sort", "password,asc").header("Authorization", bearer(root)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].username").value("bob"))
                .andExpect(jsonPath("$.data.content[0].password").doesNotExist());
    }

    @Test
    void blockStopsLoginAndRefreshUntilUnblocked() throws Exception {
        String bobId = bob.at("/user/userId").asText();

        mvc.perform(post("/api/v1/admin/users/" + bobId + "/block").header("Authorization", bearer(root)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.blocked").value(true));

        assertThat(auth.login("bob", PASSWORD).path("errorCode").asText()).isEqualTo("USER_BLOCKED");
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", bob.path("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/admin/users/" + bobId + "/unblock").header("Authorization", bearer(root)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.blocked").value(false));
        assertThat(auth.login("bob", PASSWORD).path("success").asBoolean()).isTrue();
    }

    @Test
    void promotedUserGetsAdminAccessAfterTheNextLogin() throws Exception {
        String bobId = bob.at("/user/userId").asText();

        mvc.perform(put("/api/v1/admin/users/" + bobId + "/role").header("Authorization", bearer(root))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.oldRole").value("USER"))
                .andExpect(jsonPath("$.data.newRole").value("ADMIN"));

        JsonNode relogin = auth.login("bob", PASSWORD).path("data");
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(relogin))).andExpect(status().isOk());
    }

    @Test
    void adminCannotBlockOrDemoteThemselves() throws Exception {
        String rootId = root.at("/user/userId").asText();

        mvc.perform(post("/api/v1/admin/users/" + rootId + "/block").header("Authorization", bearer(root)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("SELF_MODIFICATION"));
        mvc.perform(put("/api/v1/admin/users/" + rootId + "/role").header("Authorization", bearer(root))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRoleIs400() throws Exception {
        mvc.perform(put("/api/v1/admin/users/" + bob.at("/user/userId").asText() + "/role").header("Authorization", bearer(root))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());
    }
}
