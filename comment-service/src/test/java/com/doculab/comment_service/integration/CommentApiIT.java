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
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full app against Postgres, with document-service replaced by a real HTTP stub. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class CommentApiIT {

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
    final UUID strangerId = UUID.randomUUID();
    final String owner = "Bearer " + TestTokens.access(ownerId, "owner", "USER");
    final String reader = "Bearer " + TestTokens.access(readerId, "reader", "USER");
    final String stranger = "Bearer " + TestTokens.access(strangerId, "stranger", "USER");

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM comments");
        DOCUMENTS.reset();
        DOCUMENTS.grant(doc, ownerId, owner, "OWNER");
        DOCUMENTS.grant(doc, ownerId, reader, "READER");
    }

    @Test
    void redditStyleThreadIsReturnedAsATree() throws Exception {
        String c1 = id(comment(owner, "comment1", "DOUBT", null));
        String r1 = id(reply(reader, c1, "reply1"));
        String r11 = id(reply(owner, r1, "reply1.1"));
        reply(reader, r11, "reply1.1.1");
        reply(reader, r1, "reply1.2");
        reply(owner, c1, "reply2");

        mvc.perform(get("/api/v1/documents/" + doc + "/comments").header(HttpHeaders.AUTHORIZATION, reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].text").value("comment1"))
                .andExpect(jsonPath("$.data[0].replies[0].text").value("reply1"))
                .andExpect(jsonPath("$.data[0].replies[0].replies[0].text").value("reply1.1"))
                .andExpect(jsonPath("$.data[0].replies[0].replies[0].replies[0].text").value("reply1.1.1"))
                .andExpect(jsonPath("$.data[0].replies[0].replies[1].text").value("reply1.2"))
                .andExpect(jsonPath("$.data[0].replies[1].text").value("reply2"))
                .andExpect(jsonPath("$.data[0].replies[0].targetUserId").value(ownerId.toString()))
                .andExpect(jsonPath("$.data[0].replies[0].type").value("DOUBT"));
    }

    @Test
    void segmentCommentsCanBeFiltered() throws Exception {
        comment(owner, "whole doc", "SUGGESTION", null);
        comment(reader, "on block", "BUG", "block-7");

        mvc.perform(get("/api/v1/documents/" + doc + "/comments").param("segmentId", "block-7").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].text").value("on block"))
                .andExpect(jsonPath("$.data[0].type").value("BUG"));
    }

    @Test
    void peopleWithoutDocumentAccessGet404() throws Exception {
        comment(stranger, "hi", "DOUBT", null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("DOCUMENT_NOT_FOUND"));
        mvc.perform(get("/api/v1/documents/" + doc + "/comments").header(HttpHeaders.AUTHORIZATION, stranger))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + doc + "/comments")).andExpect(status().isUnauthorized());
    }

    @Test
    void authorEditsOthersCannotOwnerModeratesAndRepliesSurvive() throws Exception {
        String byReader = id(comment(reader, "original", "CONFLICT", null));
        reply(owner, byReader, "answer");

        edit(owner, byReader, "hijack").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("NOT_AUTHOR"));
        edit(reader, byReader, "fixed typo").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.text").value("fixed typo")).andExpect(jsonPath("$.data.edited").value(true));

        mvc.perform(delete("/api/v1/documents/" + doc + "/comments/" + byReader).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/documents/" + doc + "/comments").header(HttpHeaders.AUTHORIZATION, reader))
                .andExpect(jsonPath("$.data[0].deleted").value(true))
                .andExpect(jsonPath("$.data[0].text").doesNotExist())
                .andExpect(jsonPath("$.data[0].commenterId").doesNotExist())
                .andExpect(jsonPath("$.data[0].replies[0].text").value("answer"));
        reply(reader, byReader, "late").andExpect(status().isConflict());
    }

    @Test
    void readerCannotDeleteSomeoneElsesComment() throws Exception {
        String byOwner = id(comment(owner, "keep me", "DOUBT", null));

        mvc.perform(delete("/api/v1/documents/" + doc + "/comments/" + byOwner).header(HttpHeaders.AUTHORIZATION, reader))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("CANNOT_DELETE"));
    }

    @Test
    void commentIdsAreScopedToTheirDocument() throws Exception {
        String c = id(comment(owner, "x", "DOUBT", null));
        UUID other = UUID.randomUUID();
        DOCUMENTS.grant(other, ownerId, owner, "OWNER");

        reply(owner, c, "cross", other).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));
    }

    @Test
    void validation() throws Exception {
        comment(owner, " ", "DOUBT", null).andExpect(status().isBadRequest());
        comment(owner, "x", "RANT", null).andExpect(status().isBadRequest());
        comment(owner, "x".repeat(5001), "DOUBT", null).andExpect(status().isBadRequest());
    }

    @Test
    void documentServiceOutageFailsClosed() throws Exception {
        DOCUMENTS.forceStatus(500);

        comment(owner, "x", "DOUBT", null).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("DOCUMENT_SERVICE_UNAVAILABLE"));
    }

    private ResultActions comment(String token, String text, String type, String segment) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("type", type);
        body.put("segmentId", segment);
        return mvc.perform(post("/api/v1/documents/" + doc + "/comments").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions reply(String token, String parent, String text) throws Exception {
        return reply(token, parent, text, doc);
    }

    private ResultActions reply(String token, String parent, String text, UUID documentId) throws Exception {
        return mvc.perform(post("/api/v1/documents/" + documentId + "/comments/" + parent + "/replies")
                .header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("text", text))));
    }

    private ResultActions edit(String token, String comment, String text) throws Exception {
        return mvc.perform(patch("/api/v1/documents/" + doc + "/comments/" + comment).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("text", text))));
    }

    private String id(ResultActions result) throws Exception {
        JsonNode body = json.readTree(result.andReturn().getResponse().getContentAsString());
        return body.at("/data/commentId").asText();
    }
}
