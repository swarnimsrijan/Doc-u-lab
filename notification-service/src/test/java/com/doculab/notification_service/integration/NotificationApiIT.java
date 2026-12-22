package com.doculab.notification_service.integration;

import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.NotificationService;
import com.doculab.notification_service.support.TestTokens;
import com.doculab.notification_service.support.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class NotificationApiIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired NotificationService notifications;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM notifications");
        jdbc.update("DELETE FROM known_users");
        jdbc.update("INSERT INTO known_users (user_id, username, email, updated_at) VALUES (?, 'bob', 'bob@example.com', now())", bobId);
    }

    Notification draft(UUID recipient, String excerpt, UUID eventId) {
        return Notification.builder().recipientId(recipient).type(NotificationType.COMMENT_ADDED)
                .actorId(bobId).documentId(UUID.randomUUID()).documentTitle("Plan")
                .commentId(UUID.randomUUID()).excerpt(excerpt).sourceEventId(eventId).build();
    }

    /** Records n notifications for alice, oldest first, and returns their ids newest first. */
    List<String> seed(int n) throws Exception {
        for (int i = 0; i < n; i++) {
            assertThat(notifications.record(draft(aliceId, "note " + i, UUID.randomUUID()))).isTrue();
            Thread.sleep(2); // distinct created_at
        }
        JsonNode page = json.readTree(mvc.perform(get("/api/v1/notifications").param("size", "50")
                .header(HttpHeaders.AUTHORIZATION, alice)).andReturn().getResponse().getContentAsString());
        List<String> ids = new ArrayList<>();
        page.at("/data/content").forEach(c -> ids.add(c.get("notificationId").asText()));
        return ids;
    }

    long unread(String bearer) throws Exception {
        return json.readTree(mvc.perform(get("/api/v1/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).at("/data/unread").asLong();
    }

    @Test
    void listIsNewestFirstPagedAndOnlyTheCallers() throws Exception {
        notifications.record(draft(bobId, "for bob", UUID.randomUUID()));
        seed(3);

        mvc.perform(get("/api/v1/notifications").param("size", "2").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content[0].excerpt").value("note 2"))
                .andExpect(jsonPath("$.data.content[1].excerpt").value("note 1"))
                .andExpect(jsonPath("$.data.content[0].actorName").value("bob"))
                .andExpect(jsonPath("$.data.content[0].documentTitle").value("Plan"))
                .andExpect(jsonPath("$.data.content[0].type").value("COMMENT_ADDED"))
                .andExpect(jsonPath("$.data.content[0].read").value(false))
                .andExpect(jsonPath("$.data.content[0].recipientId").doesNotExist());
        assertThat(unread(alice)).isEqualTo(3);
        assertThat(unread(bob)).isEqualTo(1);
    }

    @Test
    void aRedeliveredEventNotifiesEachRecipientOnce() {
        UUID event = UUID.randomUUID();
        assertThat(notifications.record(draft(aliceId, "x", event))).isTrue();
        assertThat(notifications.record(draft(aliceId, "x", event))).isFalse();
        assertThat(notifications.record(draft(bobId, "x", event))).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Long.class)).isEqualTo(2);
        // Email is off by default: nothing is queued.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_deliveries", Long.class)).isZero();
    }

    @Test
    void markOneSomeAndAll() throws Exception {
        List<String> ids = seed(4);

        mvc.perform(post("/api/v1/notifications/{id}/read", ids.get(0)).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.marked").value(1)).andExpect(jsonPath("$.data.unread").value(3));
        // Again: fine, nothing changes.
        mvc.perform(post("/api/v1/notifications/{id}/read", ids.get(0)).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.marked").value(0));
        mvc.perform(get("/api/v1/notifications").param("unreadOnly", "true").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.totalElements").value(3));

        mvc.perform(post("/api/v1/notifications/read").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("ids", List.of(ids.get(1), ids.get(2), UUID.randomUUID())))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.marked").value(2)).andExpect(jsonPath("$.data.unread").value(1));

        mvc.perform(post("/api/v1/notifications/read-all").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.marked").value(1)).andExpect(jsonPath("$.data.unread").value(0));
        mvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.content[0].read").value(true));
    }

    @Test
    void nobodyCanReadOrChangeSomeoneElsesNotifications() throws Exception {
        List<String> ids = seed(2);

        mvc.perform(post("/api/v1/notifications/{id}/read", ids.get(0)).header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOTIFICATION_NOT_FOUND"));
        mvc.perform(post("/api/v1/notifications/read").header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("ids", ids))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.marked").value(0));
        mvc.perform(post("/api/v1/notifications/read-all").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(jsonPath("$.data.marked").value(0));
        mvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        assertThat(unread(alice)).isEqualTo(2);
    }

    @Test
    void requiresAValidAccessToken() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/notifications/read-all")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsBadInput() throws Exception {
        mvc.perform(get("/api/v1/notifications").param("size", "51").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/notifications").param("page", "-1").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/notifications/read").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        mvc.perform(post("/api/v1/notifications/{id}/read", "not-a-uuid").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isBadRequest());
    }
}
