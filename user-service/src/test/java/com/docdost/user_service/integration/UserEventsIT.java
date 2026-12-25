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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static com.docdost.user_service.support.AuthClient.PASSWORD;
import static com.docdost.user_service.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Registration and profile changes write their events to the outbox in the same transaction.
 * Publishing to Kafka is covered by libs/doculab-events; events are disabled here.
 */
@IntegrationTest
@TestPropertySource(properties = "doculab.admin.emails=root@example.com")
class UserEventsIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    AuthClient auth;

    @BeforeEach
    void clean() {
        users.deleteAll();
        jdbc.update("DELETE FROM outbox_events");
        auth = new AuthClient(mvc, json);
    }

    record Row(String topic, String key, JsonNode envelope) {
    }

    List<Row> outbox() {
        return jdbc.query("SELECT topic, event_key, payload FROM outbox_events ORDER BY seq", (rs, i) -> {
            try {
                return new Row(rs.getString(1), rs.getString(2), json.readTree(rs.getString(3)));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    void changeUsername(JsonNode user, String name, int expected) throws Exception {
        mvc.perform(put("/api/v1/users/me/username").header("Authorization", bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("newUsername", name))))
                .andExpect(status().is(expected));
    }

    void changeEmail(JsonNode user, String email, String password, int expected) throws Exception {
        mvc.perform(put("/api/v1/users/me/email").header("Authorization", bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("newEmail", email, "currentPassword", password))))
                .andExpect(status().is(expected));
    }

    @Test
    void registrationAndProfileChangesProduceEventsInOrder() throws Exception {
        JsonNode alice = auth.register("alice");
        String id = alice.at("/user/userId").asText();
        changeUsername(alice, "alice_renamed", 200);
        changeEmail(alice, "A2@Example.com", PASSWORD, 200);

        List<Row> rows = outbox();
        assertThat(rows).extracting(Row::topic).containsExactly("user.registered", "user.updated", "user.updated");
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.key()).isEqualTo(id);
            assertThat(r.envelope().get("type").asText()).isEqualTo(r.topic());
            assertThat(r.envelope().get("version").asInt()).isEqualTo(1);
            assertThat(r.envelope().get("actorId").asText()).isEqualTo(id);
            assertThat(r.envelope().at("/data/userId").asText()).isEqualTo(id);
            // Never the password or its hash.
            assertThat(r.envelope().toString()).doesNotContain(PASSWORD).doesNotContain("$2a$");
        });
        assertThat(rows.get(0).envelope().at("/data/username").asText()).isEqualTo("alice");
        assertThat(rows.get(0).envelope().at("/data/email").asText()).isEqualTo("alice@example.com");
        assertThat(rows.get(1).envelope().at("/data/username").asText()).isEqualTo("alice_renamed");
        assertThat(rows.get(1).envelope().at("/data/email").asText()).isEqualTo("alice@example.com");
        assertThat(rows.get(2).envelope().at("/data/username").asText()).isEqualTo("alice_renamed");
        assertThat(rows.get(2).envelope().at("/data/email").asText()).isEqualTo("a2@example.com");
    }

    @Test
    void refusedOrNoOpChangesProduceNoEvents() throws Exception {
        JsonNode alice = auth.register("alice");
        auth.register("bob");
        jdbc.update("DELETE FROM outbox_events");

        changeUsername(alice, "BOB", 409);                              // taken
        changeUsername(alice, "alice", 200);                            // unchanged
        changeEmail(alice, "a2@example.com", "wrong-one", 403);         // wrong password
        changeEmail(alice, "bob@example.com", PASSWORD, 409);           // taken
        changeEmail(alice, "Alice@Example.com", PASSWORD, 200);         // unchanged
        assertThat(auth.register("alice").has("accessToken")).isFalse(); // duplicate registration

        assertThat(outbox()).isEmpty();
    }

    @Test
    void adminActionsAreAnnouncedOnceAndActedByTheAdmin() throws Exception {
        JsonNode root = auth.register("root");
        JsonNode bob = auth.register("bob");
        String rootId = root.at("/user/userId").asText();
        String bobId = bob.at("/user/userId").asText();
        jdbc.update("DELETE FROM outbox_events");

        for (String path : List.of("/block", "/block", "/unblock", "/unblock")) {
            mvc.perform(post("/api/v1/admin/users/" + bobId + path).header("Authorization", bearer(root)))
                    .andExpect(status().isOk());
        }
        for (String role : List.of("ADMIN", "ADMIN")) {
            mvc.perform(put("/api/v1/admin/users/" + bobId + "/role").header("Authorization", bearer(root))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}"))
                    .andExpect(status().isOk());
        }

        List<Row> rows = outbox();
        assertThat(rows).extracting(Row::topic).containsExactly("user.blocked", "user.unblocked", "user.role.updated");
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.key()).isEqualTo(bobId);
            assertThat(r.envelope().get("actorId").asText()).isEqualTo(rootId);
            assertThat(r.envelope().at("/data/userId").asText()).isEqualTo(bobId);
            assertThat(r.envelope().at("/data/email").isMissingNode()).isTrue();
        });
        assertThat(rows.get(2).envelope().at("/data/oldRole").asText()).isEqualTo("USER");
        assertThat(rows.get(2).envelope().at("/data/newRole").asText()).isEqualTo("ADMIN");
    }
}
