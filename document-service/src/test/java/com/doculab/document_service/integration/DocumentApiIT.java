package com.doculab.document_service.integration;

import com.doculab.document_service.support.IntegrationTest;
import com.doculab.document_service.support.TestProperties;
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
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class DocumentApiIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final UUID adminId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");
    final String admin = "Bearer " + TestTokens.access(adminId, "root", "ADMIN");

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM documents");
    }

    @Test
    void createWithMemeNameThenReadBack() throws Exception {
        JsonNode created = data(create(alice, null, "MARKDOWN", "# Hello").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value(matchesPattern("[A-Za-z-]+ [A-Za-z]+ \\d{2}")))
                .andExpect(jsonPath("$.data.myAccess").value("OWNER"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.revision").value(0)));

        mvc.perform(get("/api/v1/documents/" + id(created)).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("# Hello"))
                .andExpect(jsonPath("$.data.ownerId").value(aliceId.toString()));
    }

    @Test
    void listShowsOnlyOwnedAndSharedDocuments() throws Exception {
        create(alice, "Alice private", "MARKDOWN", "a");
        String shared = id(data(create(alice, "Alice shared", "MARKDOWN", "b")));
        create(bob, "Bob doc", "MARKDOWN", "c");
        share(shared, bobId, "READER");

        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[?(@.title == 'Alice shared')].myAccess").value("READER"))
                .andExpect(jsonPath("$.data.content[?(@.title == 'Alice private')]").isEmpty());
    }

    @Test
    void strangersGet404AndCannotProbeIds() throws Exception {
        String doc = id(data(create(alice, "Secret", "MARKDOWN", "x")));

        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("DOCUMENT_NOT_FOUND"));
        mvc.perform(get("/api/v1/documents/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("DOCUMENT_NOT_FOUND"));
        edit(bob, doc, "hacked", 0).andExpect(status().isNotFound());
    }

    @Test
    void readerCanReadButNotEditEditorCanEditButNotRename() throws Exception {
        String doc = id(data(create(alice, "Plan", "MARKDOWN", "v0")));
        share(doc, bobId, "READER");

        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, bob)).andExpect(status().isOk());
        edit(bob, doc, "v1", 0).andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_ROLE"));

        jdbc.update("UPDATE document_permissions SET role = 'EDITOR' WHERE user_id = ?", bobId);
        edit(bob, doc, "v1", 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(1))
                .andExpect(jsonPath("$.data.contentUpdatedBy").value(bobId.toString()));
        rename(bob, doc, "Mine now").andExpect(status().isForbidden());
        delete(bob, doc).andExpect(status().isForbidden());
    }

    @Test
    void concurrentEditsOnTheSameRevisionConflict() throws Exception {
        String doc = id(data(create(alice, "Race", "MARKDOWN", "base")));
        share(doc, bobId, "EDITOR");

        edit(alice, doc, "alice edit", 0).andExpect(status().isOk());
        edit(bob, doc, "bob edit", 0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("EDIT_CONFLICT"))
                .andExpect(jsonPath("$.details.currentRevision").value(1));
        edit(bob, doc, "bob edit after reload", 1).andExpect(status().isOk());

        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.content").value("bob edit after reload"))
                .andExpect(jsonPath("$.data.revision").value(2));
    }

    @Test
    void contentIsValidatedForItsType() throws Exception {
        create(alice, "Bad", "JSON", "{\"a\":").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CONTENT"));
        String doc = id(data(create(alice, "Good", "JSON", "{\"a\":1}")));
        edit(alice, doc, "not json", 0).andExpect(status().isBadRequest());

        create(alice, "XXE", "XML", "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><x>&e;</x>")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").value(containsString("XML")));
        create(alice, "Huge", "MARKDOWN", "x".repeat(5000)).andExpect(status().isPayloadTooLarge());
        create(alice, "No type", null, "x").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fieldErrors.type").exists());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM documents", Integer.class)).isEqualTo(1);
    }

    @Test
    void ownerRenamesAndDeletesAfterwhichItIsGone() throws Exception {
        String doc = id(data(create(alice, "Old", "YAML", "a: 1")));

        rename(alice, doc, "  New name ").andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("New name"));
        delete(alice, doc).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, alice)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM documents WHERE document_id = ?::uuid",
                Boolean.class, doc)).isTrue();
    }

    @Test
    void adminCanReadEditAndDeleteAnyDocument() throws Exception {
        String doc = id(data(create(alice, "Moderated", "MARKDOWN", "x")));

        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.myAccess").value("ADMIN"));
        edit(admin, doc, "moderated", 0).andExpect(status().isOk());
        delete(admin, doc).andExpect(status().isNoContent());
    }

    @Test
    void downloadUsesSafeFilenameAndTypeMediaType() throws Exception {
        String doc = id(data(create(alice, "../My Plan: v2", "YAML", "a: 1\n")));

        mvc.perform(get("/api/v1/documents/" + doc + "/download").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename=\"my-plan-v2.yaml\"")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("application/yaml")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().string("a: 1\n"));
    }

    @Test
    void tokensMustBeValidAccessTokensFromUserService() throws Exception {
        mvc.perform(get("/api/v1/documents")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
        String refresh = TestTokens.token(aliceId, "alice", "USER", "REFRESH", TestProperties.ISSUER, 60_000);
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
        String foreign = TestTokens.token(aliceId, "alice", "ADMIN", "ACCESS", "someone-else", 60_000);
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, "Bearer " + foreign))
                .andExpect(status().isUnauthorized());
        String expired = TestTokens.token(aliceId, "alice", "USER", "ACCESS", TestProperties.ISSUER, -5_000);
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() throws Exception {
        mvc.perform(options("/api/v1/documents").header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
        mvc.perform(options("/api/v1/documents").header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void websocketEndpointIsGone() throws Exception {
        mvc.perform(get("/ws/info")).andExpect(status().isUnauthorized());
        mvc.perform(get("/ws/info").header(HttpHeaders.AUTHORIZATION, alice)).andExpect(status().isNotFound());
    }

    private ResultActions create(String token, String title, String type, String content) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("type", type);
        body.put("content", content);
        return mvc.perform(post("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions edit(String token, String doc, String content, long baseRevision) throws Exception {
        return mvc.perform(put("/api/v1/documents/" + doc + "/content").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("content", content, "baseRevision", baseRevision))));
    }

    private ResultActions rename(String token, String doc, String title) throws Exception {
        return mvc.perform(patch("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("title", title))));
    }

    private ResultActions delete(String token, String doc) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, token));
    }

    private void share(String doc, UUID userId, String role) {
        jdbc.update("INSERT INTO document_permissions (permission_id, document_id, user_id, role, granted_by, granted_at) "
                + "VALUES (gen_random_uuid(), ?::uuid, ?, ?, ?, now())", doc, userId, role, aliceId);
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("data");
    }

    private static String id(JsonNode data) {
        return data.path("documentId").asText();
    }
}
