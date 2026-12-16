package com.doculab.document_service.integration;

import com.doculab.document_service.support.IntegrationTest;
import com.doculab.document_service.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class SharingIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final UUID carolId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");
    final String carol = "Bearer " + TestTokens.access(carolId, "carol", "USER");
    String doc;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM documents");
        String body = mvc.perform(post("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Shared\",\"type\":\"MARKDOWN\",\"content\":\"v0\"}"))
                .andReturn().getResponse().getContentAsString();
        doc = json.readTree(body).at("/data/documentId").asText();
    }

    @Test
    void ownerSharesAsReaderThenUpgradesToEditor() throws Exception {
        share(alice, bobId, "READER").andExpect(status().isOk()).andExpect(jsonPath("$.data.access").value("READER"));
        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.myAccess").value("READER"));
        edit(bob, 0).andExpect(status().isForbidden());

        share(alice, bobId, "EDITOR").andExpect(status().isOk()).andExpect(jsonPath("$.data.access").value("EDITOR"));
        edit(bob, 0).andExpect(status().isOk());

        mvc.perform(get("/api/v1/documents/" + doc + "/collaborators").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].userId").value(aliceId.toString()))
                .andExpect(jsonPath("$.data[0].access").value("OWNER"))
                .andExpect(jsonPath("$.data[1].access").value("EDITOR"));
    }

    @Test
    void onlyTheOwnerCanShareEvenEditorsCannot() throws Exception {
        share(alice, bobId, "EDITOR");

        share(bob, carolId, "READER").andExpect(status().isForbidden());
        share(carol, carolId, "EDITOR").andExpect(status().isNotFound());
    }

    @Test
    void revokeRemovesAccessAndCollaboratorsCanLeave() throws Exception {
        share(alice, bobId, "READER");
        share(alice, carolId, "READER");

        mvc.perform(delete("/api/v1/documents/" + doc + "/collaborators/" + bobId).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, bob)).andExpect(status().isNotFound());

        mvc.perform(delete("/api/v1/documents/" + doc + "/collaborators/" + aliceId).header(HttpHeaders.AUTHORIZATION, carol))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/documents/" + doc + "/collaborators/" + carolId).header(HttpHeaders.AUTHORIZATION, carol))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, carol))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void invalidShares() throws Exception {
        share(alice, aliceId, "EDITOR").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CANNOT_SHARE_WITH_OWNER"));
        share(alice, bobId, "OWNER").andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/documents/" + doc + "/collaborators/" + bobId).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("SHARE_NOT_FOUND"));
    }

    @Test
    void deletingTheDocumentRemovesItForCollaborators() throws Exception {
        share(alice, bobId, "EDITOR");

        mvc.perform(delete("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get("/api/v1/documents/" + doc + "/collaborators").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound());
    }

    private ResultActions share(String token, UUID userId, String role) throws Exception {
        return mvc.perform(put("/api/v1/documents/" + doc + "/collaborators/" + userId).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("role", role))));
    }

    private ResultActions edit(String token, long revision) throws Exception {
        return mvc.perform(put("/api/v1/documents/" + doc + "/content").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("content", "edited", "baseRevision", revision))));
    }
}
