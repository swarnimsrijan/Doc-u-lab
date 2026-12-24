package com.doculab.collaboration_service.integration;

import com.doculab.collaboration_service.integration.CollaborationIT.User;
import com.doculab.collaboration_service.room.Room;
import com.doculab.collaboration_service.room.RoomRegistry;
import com.doculab.collaboration_service.scheduler.StoredRoomRetentionJob;
import com.doculab.collaboration_service.service.RoomPersistenceService;
import com.doculab.collaboration_service.support.StubDocumentService;
import com.doculab.collaboration_service.support.TestSocket;
import com.doculab.collaboration_service.support.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.doculab.collaboration_service.integration.CollaborationIT.b64;
import static com.doculab.collaboration_service.integration.CollaborationIT.unb64;
import static org.assertj.core.api.Assertions.assertThat;

/** Rooms are stored in Postgres, so idle eviction and restarts keep the lineage and its edits. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class RoomPersistenceIT {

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

    @LocalServerPort int port;
    @Autowired RoomRegistry rooms;
    @Autowired RoomPersistenceService persistence;
    @Autowired StoredRoomRetentionJob retention;
    @Autowired JdbcTemplate jdbc;

    TestSocket join(UUID documentId, User user) throws Exception {
        TestSocket socket = TestSocket.open(port, "/ws/documents/" + documentId, CollaborationIT.ORIGIN);
        socket.send(Map.of("type", "auth", "token", user.token()));
        return socket;
    }

    /** Waits for the server to see every socket close, then drops the in-memory room. */
    void unload(UUID documentId) throws InterruptedException {
        Room room = rooms.get(documentId);
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (true) {
            synchronized (room) {
                if (room.memberCount() == 0) {
                    break;
                }
            }
            assertThat(System.nanoTime()).as("members left").isLessThan(deadline);
            Thread.sleep(20);
        }
        rooms.evictIdle(Instant.now().plus(Duration.ofDays(1)), Duration.ofMinutes(10));
        assertThat(rooms.get(documentId)).isNull();
    }

    @Test
    void unsavedEditsSurviveIdleEvictionWithTheSameRoomId() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("base");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");

        String roomId;
        try (TestSocket a = join(doc, alice)) {
            roomId = a.next("init").path("roomId").asText();
            for (int i = 1; i <= 3; i++) {
                a.send(Map.of("type", "update", "data", b64("u" + i)));
                a.next("ack");
            }
        }
        unload(doc);

        try (TestSocket a = join(doc, alice)) {
            JsonNode init = a.next("init");
            assertThat(init.path("roomId").asText()).isEqualTo(roomId);
            assertThat(init.path("baseContent").asText()).isEqualTo("base");
            assertThat(init.path("seq").asLong()).isEqualTo(3);
            assertThat(init.path("updates")).hasSize(3);
            assertThat(unb64(init.path("updates").get(2).path("data"))).isEqualTo("u3");
            a.send(Map.of("type", "update", "data", b64("u4")));
            assertThat(a.next("ack").path("seq").asLong()).isEqualTo(4);
        }
        assertThat(DOCUMENTS.saves()).noneMatch(s -> s.documentId().equals(doc));
    }

    @Test
    void compactionAndSavePositionAreStored() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("v0");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            for (int i = 1; i <= 3; i++) {
                a.send(Map.of("type", "update", "data", b64("u" + i)));
                a.next("ack");
            }
            a.send(Map.of("type", "save", "text", "v1", "snapshot", b64("merged"), "upToSeq", 3));
            a.next("saved");
            a.send(Map.of("type", "update", "data", b64("u4")));
            a.next("ack");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collab_updates WHERE document_id = ?", Long.class, doc))
                .isEqualTo(2);
        assertThat(jdbc.queryForMap("SELECT seq, saved_seq, saved_revision, saved_text FROM collab_rooms WHERE document_id = ?", doc))
                .containsEntry("seq", 4L).containsEntry("saved_seq", 3L).containsEntry("saved_revision", 1L)
                .containsEntry("saved_text", "v1");
        unload(doc);

        try (TestSocket a = join(doc, alice)) {
            JsonNode init = a.next("init");
            assertThat(init.path("updates")).hasSize(2);
            assertThat(unb64(init.path("updates").get(0).path("data"))).isEqualTo("merged");
            assertThat(init.path("updates").get(0).path("seq").asLong()).isEqualTo(3);
            // The stored save position means the same text isn't saved again.
            int before = DOCUMENTS.saves().size();
            a.send(Map.of("type", "save", "text", "v1", "upToSeq", 4));
            a.next("saved");
            assertThat(DOCUMENTS.saves()).hasSize(before);
        }
    }

    @Test
    void outsideEditAfterEverythingWasSavedStartsANewLineage() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("v0");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        String roomId;
        try (TestSocket a = join(doc, alice)) {
            roomId = a.next("init").path("roomId").asText();
            a.send(Map.of("type", "update", "data", b64("u1")));
            a.next("ack");
            a.send(Map.of("type", "save", "text", "v1", "upToSeq", 1));
            a.next("saved");
        }
        unload(doc);
        DOCUMENTS.editOutside(doc, "restored from a version");

        try (TestSocket a = join(doc, alice)) {
            JsonNode init = a.next("init");
            assertThat(init.path("roomId").asText()).isNotEqualTo(roomId);
            assertThat(init.path("baseContent").asText()).isEqualTo("restored from a version");
            assertThat(init.path("seq").asLong()).isZero();
            assertThat(init.path("updates")).isEmpty();
        }
    }

    @Test
    void outsideEditDoesNotDiscardUnsavedStoredEdits() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("v0");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        String roomId;
        try (TestSocket a = join(doc, alice)) {
            roomId = a.next("init").path("roomId").asText();
            a.send(Map.of("type", "update", "data", b64("offline work")));
            a.next("ack");
        }
        unload(doc);
        DOCUMENTS.editOutside(doc, "someone else's REST edit");

        try (TestSocket a = join(doc, alice)) {
            JsonNode init = a.next("init");
            assertThat(init.path("roomId").asText()).isEqualTo(roomId);
            assertThat(unb64(init.path("updates").get(0).path("data"))).isEqualTo("offline work");
        }
    }

    @Test
    void purgeRemovesOnlyStaleSavedRoomsThatAreNotLive() throws Exception {
        User alice = User.create("alice");
        UUID saved = DOCUMENTS.newDocument("");
        UUID unsaved = DOCUMENTS.newDocument("");
        UUID live = DOCUMENTS.newDocument("");
        for (UUID doc : new UUID[] {saved, unsaved, live}) {
            DOCUMENTS.grant(doc, alice.token(), "OWNER");
        }
        try (TestSocket a = join(saved, alice)) {
            a.next("init");
        }
        try (TestSocket a = join(unsaved, alice)) {
            a.next("init");
            a.send(Map.of("type", "update", "data", b64("keep me")));
            a.next("ack");
        }
        unload(saved);
        unload(unsaved);
        try (TestSocket a = join(live, alice)) {
            a.next("init");
            jdbc.update("UPDATE collab_rooms SET updated_at = now() - interval '60 days' WHERE document_id IN (?, ?, ?)",
                    saved, unsaved, live);
            int purged = persistence.purgeStale(Instant.now().minus(Duration.ofDays(30)), Set.of(live));
            assertThat(purged).isEqualTo(1);
        }
        assertThat(jdbc.queryForList("SELECT document_id FROM collab_rooms WHERE document_id IN (?, ?, ?)",
                UUID.class, saved, unsaved, live)).containsExactlyInAnyOrder(unsaved, live);
        retention.purge(); // the scheduled job runs cleanly against the real store
    }

    @Test
    void deletedDocumentForgetsItsStoredRoom() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            a.send(Map.of("type", "update", "data", b64("u1")));
            a.next("ack");
            DOCUMENTS.failNextSave(doc, 404, 0);
            a.send(Map.of("type", "save", "text", "x", "upToSeq", 1));
            assertThat(a.awaitClose().getCode()).isEqualTo(4404);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collab_rooms WHERE document_id = ?", Long.class, doc))
                .isZero();
    }
}
