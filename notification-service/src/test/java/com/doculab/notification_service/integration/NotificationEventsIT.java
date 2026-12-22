package com.doculab.notification_service.integration;

import com.doculab.notification_service.service.EventIngestService;
import com.doculab.notification_service.service.RetentionService;
import com.doculab.notification_service.support.TestTokens;
import com.doculab.notification_service.support.TestcontainersConfiguration;
import com.doculab.events.EventTypes;
import com.doculab.events.MalformedEventException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static com.doculab.notification_service.support.TestEvents.data;
import static com.doculab.notification_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Events in, notifications out, through the real database; Kafka itself is in KafkaEventsIT. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class NotificationEventsIT {

    @Autowired EventIngestService ingest;
    @Autowired RetentionService retention;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID carol = UUID.randomUUID();
    final UUID dave = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();

    @BeforeEach
    void clean() {
        for (String table : List.of("notifications", "processed_events", "known_users", "known_documents", "document_members")) {
            jdbc.update("DELETE FROM " + table);
        }
        user(alice, "alice");
        user(bob, "Bob");
        user(carol, "carol");
        user(dave, "dave");
        ingest.ingest(EventTypes.DOCUMENT_CREATED, event(EventTypes.DOCUMENT_CREATED, alice,
                data("documentId", doc, "ownerId", alice, "title", "Plan", "type", "MARKDOWN")));
    }

    void user(UUID id, String name) {
        ingest.ingest(EventTypes.USER_REGISTERED, event(EventTypes.USER_REGISTERED, id,
                data("userId", id, "username", name, "email", name.toLowerCase() + "@example.com")));
    }

    void share(UUID user, String role) {
        ingest.ingest(EventTypes.DOCUMENT_SHARED, event(EventTypes.DOCUMENT_SHARED, alice,
                data("documentId", doc, "userId", user, "access", role, "title", "Plan")));
    }

    JsonNode inbox(UUID user) throws Exception {
        String body = mvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + TestTokens.access(user, "u", "USER"))).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/content");
    }

    @Test
    void sharingNotifiesTheNewCollaboratorWithWhoAndWhat() throws Exception {
        share(bob, "EDITOR");

        JsonNode bobs = inbox(bob);
        assertThat(bobs).hasSize(1);
        assertThat(bobs.get(0).get("type").asText()).isEqualTo("DOCUMENT_SHARED");
        assertThat(bobs.get(0).get("actorName").asText()).isEqualTo("alice");
        assertThat(bobs.get(0).get("documentTitle").asText()).isEqualTo("Plan");
        assertThat(inbox(alice)).isEmpty();
    }

    @Test
    void commentsReachOwnerMentionedMembersAndRepliesTheirParent() throws Exception {
        share(bob, "EDITOR");
        share(carol, "READER");
        UUID comment = UUID.randomUUID();
        // dave is mentioned but can't see the document.
        ingest.ingest(EventTypes.COMMENT_CREATED, event(EventTypes.COMMENT_CREATED, bob, data(
                "documentId", doc, "commentId", comment, "commenterId", bob, "type", "DOUBT",
                "targetUserId", null, "excerpt", "what about @carol and @dave?", "mentions", List.of("carol", "dave"))));
        ingest.ingest(EventTypes.COMMENT_REPLIED, event(EventTypes.COMMENT_REPLIED, carol, data(
                "documentId", doc, "commentId", UUID.randomUUID(), "parentId", comment, "parentAuthorId", bob,
                "commenterId", carol, "type", "DOUBT", "excerpt", "fine by me @BOB", "mentions", List.of("bob"))));

        JsonNode alices = inbox(alice);
        assertThat(alices).hasSize(1);
        assertThat(alices.get(0).get("type").asText()).isEqualTo("COMMENT_ADDED");
        assertThat(alices.get(0).get("actorName").asText()).isEqualTo("Bob");
        assertThat(alices.get(0).get("excerpt").asText()).isEqualTo("what about @carol and @dave?");
        assertThat(alices.get(0).get("commentId").asText()).isEqualTo(comment.toString());

        assertThat(inbox(carol)).extracting(n -> n.get("type").asText()).containsExactly("MENTION", "DOCUMENT_SHARED");
        // bob: shared, then mentioned in the reply (the mention replaces the reply notification).
        assertThat(inbox(bob)).extracting(n -> n.get("type").asText()).containsExactly("MENTION", "DOCUMENT_SHARED");
        assertThat(inbox(dave)).isEmpty();
    }

    @Test
    void readModelsFollowRenamesRevokesDeletesAndUsernameChanges() throws Exception {
        share(bob, "EDITOR");
        ingest.ingest(EventTypes.DOCUMENT_UPDATED, event(EventTypes.DOCUMENT_UPDATED, alice, data("documentId", doc, "title", "Plan v2")));
        ingest.ingest(EventTypes.USER_UPDATED, event(EventTypes.USER_UPDATED, carol,
                data("userId", carol, "username", "caroline", "email", "c2@example.com")));
        ingest.ingest(EventTypes.DOCUMENT_ACCESS_REVOKED, event(EventTypes.DOCUMENT_ACCESS_REVOKED, alice,
                data("documentId", doc, "userId", bob)));

        assertThat(jdbc.queryForObject("SELECT title FROM known_documents WHERE document_id = ?", String.class, doc)).isEqualTo("Plan v2");
        assertThat(jdbc.queryForObject("SELECT username FROM known_users WHERE user_id = ?", String.class, carol)).isEqualTo("caroline");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM document_members WHERE document_id = ?", Long.class, doc)).isZero();

        // bob lost access: replies to his old comments no longer reach him.
        ingest.ingest(EventTypes.COMMENT_REPLIED, event(EventTypes.COMMENT_REPLIED, alice, data(
                "documentId", doc, "commentId", UUID.randomUUID(), "parentId", UUID.randomUUID(), "parentAuthorId", bob,
                "commenterId", alice, "excerpt", "noted", "mentions", List.of())));
        assertThat(inbox(bob)).extracting(n -> n.get("type").asText()).containsExactly("DOCUMENT_SHARED");

        ingest.ingest(EventTypes.DOCUMENT_DELETED, event(EventTypes.DOCUMENT_DELETED, alice, data("documentId", doc)));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM known_documents", Long.class)).isZero();
    }

    @Test
    void aRedeliveredEventIsHandledOnce() throws Exception {
        UUID id = UUID.randomUUID();
        String shared = event(id, EventTypes.DOCUMENT_SHARED, alice,
                data("documentId", doc, "userId", bob, "access", "EDITOR", "title", "Plan"));
        ingest.ingest(EventTypes.DOCUMENT_SHARED, shared);
        ingest.ingest(EventTypes.DOCUMENT_SHARED, shared);

        assertThat(inbox(bob)).hasSize(1);
    }

    @Test
    void aMalformedEventChangesNothing() {
        long before = jdbc.queryForObject("SELECT count(*) FROM processed_events", Long.class);
        assertThatThrownBy(() -> ingest.ingest(EventTypes.DOCUMENT_SHARED, event(EventTypes.DOCUMENT_SHARED, alice,
                data("documentId", doc, "access", "EDITOR")))).isInstanceOf(MalformedEventException.class);

        // Rolled back: the event isn't marked processed, so a fixed redelivery isn't lost.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM processed_events", Long.class)).isEqualTo(before);
    }

    @Test
    void oldProcessedEventIdsArePurged() {
        jdbc.update("UPDATE processed_events SET processed_at = now() - interval '31 days' WHERE topic = ?", EventTypes.USER_REGISTERED);

        assertThat(retention.purgeProcessedEvents()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM processed_events", Long.class)).isEqualTo(1);
    }
}
