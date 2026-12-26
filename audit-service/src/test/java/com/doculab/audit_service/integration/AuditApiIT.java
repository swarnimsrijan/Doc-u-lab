package com.doculab.audit_service.integration;

import com.doculab.audit_service.service.AuditIngestService;
import com.doculab.audit_service.support.TestTokens;
import com.doculab.audit_service.support.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static com.doculab.audit_service.support.TestEvents.data;
import static com.doculab.audit_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The admin API over real Postgres, with events fed straight to the ingest service.
 * The table can't be cleaned between tests (it is append-only), so each test uses fresh ids.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AuditApiIT {

    @Autowired MockMvc mvc;
    @Autowired AuditIngestService ingest;
    @Autowired JdbcTemplate jdbc;

    final UUID admin = UUID.randomUUID();
    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();
    final UUID sharedEvent = UUID.randomUUID();

    String adminToken() {
        return "Bearer " + TestTokens.access(admin, "root", "ADMIN");
    }

    @BeforeEach
    void seed() throws InterruptedException {
        ingest.ingest("document.created", event("document.created", alice,
                data("documentId", doc, "ownerId", alice, "title", "Plan", "type", "MARKDOWN")));
        Thread.sleep(5);
        ingest.ingest("document.shared", event(sharedEvent, "document.shared", alice,
                data("documentId", doc, "userId", bob, "access", "EDITOR", "title", "Plan")));
        Thread.sleep(5);
        ingest.ingest("user.blocked", event("user.blocked", admin, data("userId", bob)));
    }

    @Test
    void onlyAdminsCanRead() throws Exception {
        mvc.perform(get("/api/v1/audit/events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/audit/events").header("Authorization", "Bearer " + TestTokens.access(alice, "alice", "USER")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/audit/events/" + sharedEvent)
                        .header("Authorization", "Bearer " + TestTokens.access(alice, "alice", "USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void filtersCombineAndResultsAreNewestFirst() throws Exception {
        mvc.perform(get("/api/v1/audit/events").param("documentId", doc.toString()).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].type").value("document.shared"))
                .andExpect(jsonPath("$.data.content[1].type").value("document.created"));

        mvc.perform(get("/api/v1/audit/events").param("userId", bob.toString()).header("Authorization", adminToken()))
                .andExpect(jsonPath("$.data.content", hasSize(2)))
                .andExpect(jsonPath("$.data.content[0].type").value("user.blocked"))
                .andExpect(jsonPath("$.data.content[0].actorId").value(admin.toString()));

        mvc.perform(get("/api/v1/audit/events").param("userId", bob.toString()).param("type", "document.shared")
                        .param("actorId", alice.toString()).header("Authorization", adminToken()))
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].data.access").value("EDITOR"));

        mvc.perform(get("/api/v1/audit/events").param("documentId", doc.toString())
                        .param("from", "2000-01-01T00:00:00Z").param("to", "2000-01-02T00:00:00Z")
                        .header("Authorization", adminToken()))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void getsOneEventAndHidesUnknownIds() throws Exception {
        mvc.perform(get("/api/v1/audit/events/" + sharedEvent).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documentId").value(doc.toString()))
                .andExpect(jsonPath("$.data.userId").value(bob.toString()));
        mvc.perform(get("/api/v1/audit/events/" + UUID.randomUUID()).header("Authorization", adminToken()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("AUDIT_EVENT_NOT_FOUND"));
    }

    @Test
    void badFiltersAreRejected() throws Exception {
        for (String[] p : new String[][] {{"size", "101"}, {"size", "0"}, {"page", "-1"}, {"type", "DROP TABLE"},
                {"actorId", "nope"}, {"from", "yesterday"}}) {
            mvc.perform(get("/api/v1/audit/events").param(p[0], p[1]).header("Authorization", adminToken()))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/audit/events").param("from", "2026-01-02T00:00:00Z").param("to", "2026-01-01T00:00:00Z")
                        .header("Authorization", adminToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void redeliveredEventsAreStoredOnce() {
        UUID id = UUID.randomUUID();
        String message = event(id, "document.deleted", alice, data("documentId", doc));
        ingest.ingest("document.deleted", message);
        ingest.ingest("document.deleted", message);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE event_id = ?", Long.class, id)).isEqualTo(1);
    }

    @Test
    void theTableIsAppendOnlyAndTheApiHasNoWrites() throws Exception {
        assertThatThrownBy(() -> jdbc.update("UPDATE audit_events SET type = 'x' WHERE event_id = ?", sharedEvent))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_events WHERE event_id = ?", sharedEvent))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.execute("TRUNCATE audit_events")).hasMessageContaining("append-only");
        mvc.perform(delete("/api/v1/audit/events/" + sharedEvent).header("Authorization", adminToken()))
                .andExpect(status().isMethodNotAllowed());
    }
}
