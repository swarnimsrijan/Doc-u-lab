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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
// The production limit (1 MiB), so the 200,000-character index cap is exercised.
@TestPropertySource(properties = "doculab.documents.max-content-bytes=1048576")
class SearchIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");
    final String admin = "Bearer " + TestTokens.access(UUID.randomUUID(), "root", "ADMIN");

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM documents");
    }

    String create(String token, String title, String content) throws Exception {
        String body = mvc.perform(post("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", title, "type", "MARKDOWN", "content", content))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/documentId").asText();
    }

    JsonNode search(String token, String q) throws Exception {
        String body = mvc.perform(get("/api/v1/documents/search").param("q", q).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("data");
    }

    @Test
    void findsByTitleAndContentWithPrefixesAndHighlightsTheMatch() throws Exception {
        String plan = create(alice, "Quarterly plan", "We will ship the café rollout in March.");
        create(alice, "Groceries", "milk, eggs");

        JsonNode byTitle = search(alice, "quart");
        assertThat(byTitle.get("totalElements").asLong()).isEqualTo(1);
        assertThat(byTitle.at("/content/0/documentId").asText()).isEqualTo(plan);
        assertThat(byTitle.at("/content/0/myAccess").asText()).isEqualTo("OWNER");

        JsonNode byContent = search(alice, "CAFE rollout");   // accents must be typed: 'simple' doesn't unaccent
        assertThat(byContent.get("totalElements").asLong()).isZero();
        byContent = search(alice, "café roll");
        assertThat(byContent.get("totalElements").asLong()).isEqualTo(1);
        JsonNode snippet = byContent.at("/content/0/snippet");
        assertThat(snippet.findValuesAsText("text")).contains("café", "rollout");
        assertThat(snippet.toString()).contains("{\"text\":\"café\",\"match\":true}");

        assertThat(search(alice, "café eggs").get("totalElements").asLong()).isZero();   // every word must match
    }

    @Test
    void snippetsKeepTagLikeText() throws Exception {
        create(alice, "Config", "<note id=\"1\">see <b>March</b> and x<y</note> pineapple");

        JsonNode snippet = search(alice, "pineapple").at("/content/0/snippet");
        assertThat(String.join("", snippet.findValuesAsText("text"))).contains("March</b>").contains("x<y</note>");
    }

    @Test
    void onlyDocumentsTheCallerCanOpen() throws Exception {
        String mine = create(alice, "Secret roadmap", "launch codes");
        create(bob, "Bob roadmap", "his own");

        assertThat(search(bob, "roadmap").at("/content").findValuesAsText("title")).containsExactly("Bob roadmap");
        // Platform admins search their own documents too; there's no global content search.
        assertThat(search(admin, "roadmap").get("totalElements").asLong()).isZero();

        mvc.perform(put("/api/v1/documents/" + mine + "/collaborators/" + bobId).header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"READER\"}")).andExpect(status().isOk());
        JsonNode shared = search(bob, "launch");
        assertThat(shared.at("/content/0/documentId").asText()).isEqualTo(mine);
        assertThat(shared.at("/content/0/myAccess").asText()).isEqualTo("READER");

        mvc.perform(delete("/api/v1/documents/" + mine).header(HttpHeaders.AUTHORIZATION, alice)).andExpect(status().isNoContent());
        assertThat(search(bob, "launch").get("totalElements").asLong()).isZero();
        assertThat(search(alice, "launch").get("totalElements").asLong()).isZero();
    }

    @Test
    void editsAreSearchableAndTitleMatchesRankFirst() throws Exception {
        String inContent = create(alice, "Notes", "the budget is tight");
        String inTitle = create(alice, "Budget", "numbers");
        mvc.perform(put("/api/v1/documents/" + inContent + "/content").header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("content", "the budget is tight and zebra", "baseRevision", 0))))
                .andExpect(status().isOk());

        assertThat(search(alice, "budget").at("/content").findValuesAsText("documentId")).containsExactly(inTitle, inContent);
        assertThat(search(alice, "zebra").at("/content/0/documentId").asText()).isEqualTo(inContent);
    }

    @Test
    void hugeDocumentsCanBeSavedAndPagesAreBounded() throws Exception {
        StringBuilder big = new StringBuilder();
        for (int i = 0; big.length() < 1_000_000; i++) {
            big.append(UUID.nameUUIDFromBytes(Integer.toString(i).getBytes())).append(' ');
        }
        create(alice, "Huge", big.substring(0, 1_000_000));
        for (int i = 0; i < 3; i++) create(alice, "Page test " + i, "pager");

        JsonNode first = mvc.perform(get("/api/v1/documents/search").param("q", "pager").param("size", "2")
                .header(HttpHeaders.AUTHORIZATION, alice)).andReturn().getResponse().getContentAsString()
                .transform(this::read).get("data");
        assertThat(first.get("totalElements").asLong()).isEqualTo(3);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("content")).hasSize(2);
        assertThat(search(alice, "huge").get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void badQueriesAreRejectedOrMatchNothing() throws Exception {
        create(alice, "Anything", "at all");
        for (String[] p : new String[][] {{"q", ""}, {"q", "x".repeat(201)}, {"size", "51"}, {"page", "-1"}}) {
            var request = get("/api/v1/documents/search").header(HttpHeaders.AUTHORIZATION, alice);
            if (!p[0].equals("q")) request.param("q", "any");
            mvc.perform(request.param(p[0], p[1])).andExpect(status().isBadRequest());
        }
        assertThat(search(alice, "&|!:*()").get("totalElements").asLong()).isZero();
        assertThat(search(alice, "') OR 1=1 --").get("totalElements").asLong()).isZero();
        mvc.perform(get("/api/v1/documents/search").param("q", "any")).andExpect(status().isUnauthorized());
    }

    JsonNode read(String body) {
        try {
            return json.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
