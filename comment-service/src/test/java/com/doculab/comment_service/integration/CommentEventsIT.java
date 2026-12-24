package com.doculab.comment_service.integration;

import com.doculab.comment_service.support.StubDocumentService;
import com.doculab.comment_service.support.TestTokens;
import com.doculab.comment_service.support.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** New comments and replies write their events to the outbox in the same transaction. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class CommentEventsIT {

    static final StubDocumentService DOCUMENTS = start();

    static StubDocumentService start() {
        try {
            return new StubDocumentService();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void documentService(DynamicPropertyRegistry registry) {
        registry.add("doculab.document-service.base-url", DOCUMENTS::baseUrl);
    }

    @AfterAll
    static void stop() {
        DOCUMENTS.close();
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID doc = UUID.randomUUID();
    final UUID ownerId = UUID.randomUUID();
    final UUID readerId = UUID.randomUUID();
    final String owner = "Bearer " + TestTokens.access(ownerId, "owner", "USER");
    final String reader = "Bearer " + TestTokens.access(readerId, "reader", "USER");
    final String stranger = "Bearer " + TestTokens.access(UUID.randomUUID(), "stranger", "USER");

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM comments");
        jdbc.update("DELETE FROM outbox_events");
        DOCUMENTS.reset();
        DOCUMENTS.grant(doc, ownerId, owner, "OWNER");
        DOCUMENTS.grant(doc, ownerId, reader, "READER");
    }

    String post(String path, String token, Map<String, Object> body, int expected) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    List<JsonNode> outbox() {
        return jdbc.query("SELECT payload FROM outbox_events ORDER BY seq", (rs, i) -> {
            try {
                return json.readTree(rs.getString(1));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Test
    void commentAndReplyProduceEventsWithExcerptAndMentions() throws Exception {
        String longText = "@Reader please look at this. " + "detail ".repeat(100);
        String created = post("/api/v1/documents/" + doc + "/comments", owner,
                Map.of("text", longText, "type", "DOUBT"), 201);
        String commentId = json.readTree(created).at("/data/commentId").asText();
        post("/api/v1/documents/" + doc + "/comments/" + commentId + "/replies", reader,
                Map.of("text", "Done, thanks @owner"), 201);

        List<JsonNode> events = outbox();
        assertThat(events).extracting(e -> e.get("type").asText()).containsExactly("comment.created", "comment.replied");

        JsonNode c = events.get(0);
        assertThat(c.get("actorId").asText()).isEqualTo(ownerId.toString());
        assertThat(c.at("/data/documentId").asText()).isEqualTo(doc.toString());
        assertThat(c.at("/data/commentId").asText()).isEqualTo(commentId);
        assertThat(c.at("/data/type").asText()).isEqualTo("DOUBT");
        assertThat(c.at("/data/mentions").toString()).isEqualTo("[\"reader\"]");
        assertThat(c.at("/data/excerpt").asText()).hasSize(280).startsWith("@Reader please look");
        assertThat(c.toString()).doesNotContain("detail ".repeat(60));

        JsonNode r = events.get(1);
        assertThat(r.at("/data/parentId").asText()).isEqualTo(commentId);
        assertThat(r.at("/data/parentAuthorId").asText()).isEqualTo(ownerId.toString());
        assertThat(r.at("/data/commenterId").asText()).isEqualTo(readerId.toString());
        assertThat(r.at("/data/type").asText()).isEqualTo("DOUBT");
        assertThat(r.at("/data/mentions").toString()).isEqualTo("[\"owner\"]");

        assertThat(jdbc.queryForList("SELECT event_key FROM outbox_events", String.class)).containsOnly(doc.toString());
    }

    @Test
    void aReplayedCommentProducesNoSecondEvent() throws Exception {
        String key = UUID.randomUUID().toString();
        for (int i = 0; i < 3; i++) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/documents/" + doc + "/comments")
                            .header(HttpHeaders.AUTHORIZATION, owner).header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("text", "sent three times", "type", "DOUBT"))))
                    .andExpect(status().isCreated());
        }
        assertThat(outbox()).extracting(e -> e.get("type").asText()).containsExactly("comment.created");
    }

    @Test
    void refusedCommentsProduceNoEvents() throws Exception {
        post("/api/v1/documents/" + doc + "/comments", stranger, Map.of("text", "hi", "type", "DOUBT"), 404);
        post("/api/v1/documents/" + doc + "/comments", owner, Map.of("text", " ", "type", "DOUBT"), 400);
        assertThat(outbox()).isEmpty();
    }
}
