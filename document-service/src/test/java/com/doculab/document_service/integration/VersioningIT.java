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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class VersioningIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final String alice = "Bearer " + TestTokens.access(aliceId, "alice", "USER");
    final String bob = "Bearer " + TestTokens.access(bobId, "bob", "USER");
    String doc;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM documents");
        String body = mvc.perform(post("/api/v1/documents").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Spec\",\"type\":\"MARKDOWN\",\"content\":\"v1 text\"}"))
                .andReturn().getResponse().getContentAsString();
        doc = json.readTree(body).at("/data/documentId").asText();
    }

    @Test
    void publishEditPublishAndBrowseHistory() throws Exception {
        publish(alice, "first").andExpect(status().isCreated()).andExpect(jsonPath("$.data.versionNumber").value(1));
        mvc.perform(get("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED")).andExpect(jsonPath("$.data.currentVersion").value(1));

        edit(alice, "v2 text", 0);
        publish(alice, "second").andExpect(status().isCreated()).andExpect(jsonPath("$.data.versionNumber").value(2));

        mvc.perform(get("/api/v1/documents/" + doc + "/versions").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].versionNumber").value(2))
                .andExpect(jsonPath("$.data.content[0].changeSummary").value("second"))
                .andExpect(jsonPath("$.data.content[0].content").doesNotExist());
        mvc.perform(get("/api/v1/documents/" + doc + "/versions/1").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(jsonPath("$.data.content").value("v1 text"));
    }

    @Test
    void publishingUnchangedContentIsRejected() throws Exception {
        publish(alice, null).andExpect(status().isCreated());
        publish(alice, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("NOTHING_TO_PUBLISH"))
                .andExpect(jsonPath("$.details.latestVersion").value(1));
    }

    @Test
    void renameAloneIsPublishable() throws Exception {
        publish(alice, null);
        mvc.perform(patch("/api/v1/documents/" + doc).header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Spec v2\"}"));

        publish(alice, null).andExpect(status().isCreated()).andExpect(jsonPath("$.data.title").value("Spec v2"));
    }

    @Test
    void publishWithoutBodyWorks() throws Exception {
        mvc.perform(post("/api/v1/documents/" + doc + "/versions").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isCreated());
    }

    @Test
    void editorsPublishReadersOnlyRead() throws Exception {
        share(bobId, "READER");
        publish(alice, null);

        publish(bob, null).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/documents/" + doc + "/versions/1").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isOk());
        restore(bob, 1, 0).andExpect(status().isForbidden());

        jdbc.update("UPDATE document_permissions SET role = 'EDITOR'");
        edit(bob, "bob text", 0);
        publish(bob, "by bob").andExpect(status().isCreated()).andExpect(jsonPath("$.data.publishedBy").value(bobId.toString()));
    }

    @Test
    void strangersCannotSeeVersions() throws Exception {
        publish(alice, null);

        mvc.perform(get("/api/v1/documents/" + doc + "/versions").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + doc + "/versions/1").header(HttpHeaders.AUTHORIZATION, bob))
                .andExpect(status().isNotFound());
    }

    @Test
    void restoreCopiesAVersionIntoTheWorkingCopyWithConflictCheck() throws Exception {
        publish(alice, null);
        edit(alice, "later text", 0);

        restore(alice, 1, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("EDIT_CONFLICT"));
        restore(alice, 1, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("v1 text"))
                .andExpect(jsonPath("$.data.revision").value(2))
                .andExpect(jsonPath("$.data.currentVersion").value(1));
        restore(alice, 9, 2).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("VERSION_NOT_FOUND"));
    }

    @Test
    void concurrentPublishesGetConsecutiveNumbers() throws Exception {
        share(bobId, "EDITOR");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        int i = 0;
        for (String token : List.of(alice, bob)) {
            String text = "concurrent " + i++;
            results.add(pool.submit((Callable<Integer>) () -> {
                start.await();
                // Each makes its own edit so both publishes have something new.
                mvc.perform(put("/api/v1/documents/" + doc + "/content").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("content", text, "baseRevision", 0))));
                return publish(token, null).andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) {
            statuses.add(f.get());
        }
        pool.shutdown();

        List<Integer> numbers = jdbc.queryForList(
                "SELECT version_number FROM document_versions ORDER BY version_number", Integer.class);
        // Both publish (201) or the second sees nothing new (409), but numbers never collide or skip.
        assertThat(statuses).allMatch(s -> s == 201 || s == 409);
        assertThat(numbers).isEqualTo(numbers.size() == 2 ? List.of(1, 2) : List.of(1));
        assertThat(jdbc.queryForObject("SELECT current_version FROM documents", Integer.class)).isEqualTo(numbers.size());
    }

    private ResultActions publish(String token, String summary) throws Exception {
        return mvc.perform(post("/api/v1/documents/" + doc + "/versions").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(summary == null ? "{}" : json.writeValueAsString(Map.of("changeSummary", summary))));
    }

    private void edit(String token, String content, long revision) throws Exception {
        mvc.perform(put("/api/v1/documents/" + doc + "/content").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("content", content, "baseRevision", revision))))
                .andExpect(status().isOk());
    }

    private ResultActions restore(String token, int version, long baseRevision) throws Exception {
        return mvc.perform(post("/api/v1/documents/" + doc + "/versions/" + version + "/restore")
                .header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("baseRevision", baseRevision))));
    }

    private void share(UUID userId, String role) {
        jdbc.update("INSERT INTO document_permissions (permission_id, document_id, user_id, role, granted_by, granted_at) "
                + "VALUES (gen_random_uuid(), ?::uuid, ?, ?, ?, now())", doc, userId, role, aliceId);
    }
}
