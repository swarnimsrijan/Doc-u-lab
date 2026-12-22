package com.doculab.document_service.integration;

import com.doculab.document_service.support.IntegrationTest;
import com.doculab.document_service.support.TestTokens;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API calls write their events to the outbox in the same transaction. Publishing to Kafka is
 * covered by libs/doculab-events; here events are disabled, so rows stay in the table.
 */
@IntegrationTest
class DocumentEventsIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM documents");
        jdbc.update("DELETE FROM outbox_events");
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

    String create(String title) throws Exception {
        String body = mvc.perform(post("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("type", "MARKDOWN", "title", title, "content", "# secret body"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/documentId").asText();
    }

    void share(String doc, UUID user, String role) throws Exception {
        mvc.perform(put("/api/v1/documents/{d}/collaborators/{u}", doc, user).header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void theDocumentLifecycleProducesItsEventsInOrder() throws Exception {
        String doc = create("Plan");
        share(doc, bobId, "EDITOR");
        share(doc, bobId, "EDITOR");          // same role again: no new event
        share(doc, bobId, "READER");          // role change: event
        mvc.perform(patch("/api/v1/documents/{d}", doc).header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Plan v2\"}")).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/documents/{d}/collaborators/{u}", doc, bobId).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/documents/{d}", doc).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isNoContent());

        List<Row> rows = outbox();
        assertThat(rows).extracting(Row::topic).containsExactly(
                "document.created", "document.shared", "document.shared", "document.updated",
                "document.access.revoked", "document.deleted");
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.key()).isEqualTo(doc);
            assertThat(r.envelope().get("type").asText()).isEqualTo(r.topic());
            assertThat(r.envelope().get("version").asInt()).isEqualTo(1);
            assertThat(r.envelope().get("actorId").asText()).isEqualTo(aliceId.toString());
            assertThat(r.envelope().get("occurredAt").asText()).matches("\\d{4}-\\d{2}-\\d{2}T.*Z");
            assertThat(r.envelope().get("data").get("documentId").asText()).isEqualTo(doc);
        });
        JsonNode created = rows.get(0).envelope().get("data");
        assertThat(created.get("ownerId").asText()).isEqualTo(aliceId.toString());
        assertThat(created.get("title").asText()).isEqualTo("Plan");
        assertThat(created.get("type").asText()).isEqualTo("MARKDOWN");
        assertThat(rows.get(1).envelope().at("/data/userId").asText()).isEqualTo(bobId.toString());
        assertThat(rows.get(1).envelope().at("/data/access").asText()).isEqualTo("EDITOR");
        assertThat(rows.get(2).envelope().at("/data/access").asText()).isEqualTo("READER");
        assertThat(rows.get(3).envelope().at("/data/title").asText()).isEqualTo("Plan v2");
        // Document content never leaves the service.
        assertThat(rows).noneSatisfy(r -> assertThat(r.envelope().toString()).contains("secret body"));
    }

    @Test
    void refusedChangesProduceNoEvents() throws Exception {
        String doc = create("Plan");
        jdbc.update("DELETE FROM outbox_events");
        // Sharing with the owner is rejected, and bob can't share alice's document.
        mvc.perform(put("/api/v1/documents/{d}/collaborators/{u}", doc, aliceId).header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"EDITOR\"}")).andExpect(status().is4xxClientError());
        mvc.perform(put("/api/v1/documents/{d}/collaborators/{u}", doc, bobId).header(HttpHeaders.AUTHORIZATION, bob)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"EDITOR\"}")).andExpect(status().is4xxClientError());
        assertThat(outbox()).isEmpty();
    }
}
