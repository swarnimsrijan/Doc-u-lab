package com.doculab.collaboration_service.integration;

import com.doculab.collaboration_service.support.StubDocumentService;
import com.doculab.collaboration_service.support.TestSocket;
import com.doculab.collaboration_service.support.TestTokens;
import com.doculab.collaboration_service.support.TestcontainersConfiguration;
import com.doculab.collaboration_service.ws.CollabWebSocketHandler;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The real service on a random port, real WebSocket clients, and a stub document-service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class CollaborationIT {

    static final String ORIGIN = "http://localhost:5173";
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
    @Autowired CollabWebSocketHandler handler;

    record User(UUID id, String name, String token) {
        static User create(String name) {
            UUID id = UUID.randomUUID();
            return new User(id, name, TestTokens.access(id, name));
        }
    }

    TestSocket connect(UUID documentId) throws Exception {
        return TestSocket.open(port, "/ws/documents/" + documentId, ORIGIN);
    }

    TestSocket join(UUID documentId, User user) throws Exception {
        TestSocket socket = connect(documentId);
        socket.send(Map.of("type", "auth", "token", user.token()));
        return socket;
    }

    static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    static String unb64(JsonNode node) {
        return new String(Base64.getDecoder().decode(node.asText()), StandardCharsets.UTF_8);
    }

    // ---- authentication and access --------------------------------------------------------------

    @Test
    void socketThatNeverAuthenticatesIsClosed() throws Exception {
        try (TestSocket socket = connect(DOCUMENTS.newDocument(""))) {
            assertThat(socket.awaitClose().getCode()).isEqualTo(4401);
        }
    }

    @Test
    void messageBeforeAuthIsRefused() throws Exception {
        try (TestSocket socket = connect(DOCUMENTS.newDocument(""))) {
            socket.send(Map.of("type", "update", "data", b64("x")));
            assertThat(socket.awaitClose().getCode()).isEqualTo(4401);
        }
    }

    @Test
    void invalidOrWrongTypeTokensAreRefused() throws Exception {
        UUID doc = DOCUMENTS.newDocument("");
        UUID id = UUID.randomUUID();
        for (String token : new String[] {
                "not-a-jwt",
                TestTokens.token(id, "x", "REFRESH", TestTokens.ISSUER, 60_000),
                TestTokens.token(id, "x", "ACCESS", "someone-else", 60_000),
                TestTokens.token(id, "x", "ACCESS", TestTokens.ISSUER, -1_000)}) {
            try (TestSocket socket = connect(doc)) {
                socket.send(Map.of("type", "auth", "token", token));
                assertThat(socket.awaitClose().getCode()).isEqualTo(4401);
            }
        }
    }

    @Test
    void userWithoutAccessGets4404() throws Exception {
        UUID doc = DOCUMENTS.newDocument("secret text");
        try (TestSocket socket = join(doc, User.create("stranger"))) {
            assertThat(socket.awaitClose().getCode()).isEqualTo(4404);
            assertThat(String.join("", socket.rawMessages())).doesNotContain("secret text");
        }
    }

    @Test
    void documentServiceDownFailsClosed() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        DOCUMENTS.down(true);
        try (TestSocket socket = join(doc, alice)) {
            assertThat(socket.awaitClose().getCode()).isEqualTo(1011);
        } finally {
            DOCUMENTS.down(false);
        }
    }

    @Test
    void foreignOriginIsRejectedAtHandshake() {
        UUID doc = DOCUMENTS.newDocument("");
        assertThatThrownBy(() -> TestSocket.open(port, "/ws/documents/" + doc, "https://evil.example"))
                .isInstanceOf(ExecutionException.class);
    }

    @Test
    void malformedDocumentIdIsClosed() throws Exception {
        try (TestSocket socket = TestSocket.open(port, "/ws/documents/not-a-uuid", ORIGIN)) {
            assertThat(socket.awaitClose().getCode()).isEqualTo(4400);
        }
    }

    @Test
    void roomHasAMemberLimit() throws Exception {
        UUID doc = DOCUMENTS.newDocument("");
        User[] users = {User.create("u1"), User.create("u2"), User.create("u3"), User.create("u4")};
        for (User u : users) {
            DOCUMENTS.grant(doc, u.token(), "EDITOR");
        }
        try (TestSocket a = join(doc, users[0]); TestSocket b = join(doc, users[1]); TestSocket c = join(doc, users[2])) {
            a.next("init");
            b.next("init");
            c.next("init");
            try (TestSocket d = join(doc, users[3])) {
                assertThat(d.awaitClose().getCode()).isEqualTo(4429);
            }
        }
    }

    // ---- co-editing -----------------------------------------------------------------------------

    @Test
    void editorsShareUpdatesAndLateJoinersGetTheLog() throws Exception {
        User alice = User.create("alice");
        User bob = User.create("bob");
        User carol = User.create("carol");
        UUID doc = DOCUMENTS.newDocument("# hello");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        DOCUMENTS.grant(doc, bob.token(), "EDITOR");
        DOCUMENTS.grant(doc, carol.token(), "READER");

        try (TestSocket a = join(doc, alice); TestSocket b = join(doc, bob)) {
            JsonNode initA = a.next("init");
            assertThat(initA.path("baseContent").asText()).isEqualTo("# hello");
            assertThat(initA.path("canEdit").asBoolean()).isTrue();
            assertThat(initA.path("user").path("username").asText()).isEqualTo("alice");
            JsonNode initB = b.next("init");
            assertThat(initB.path("roomId").asText()).isEqualTo(initA.path("roomId").asText());

            a.send(Map.of("type", "update", "data", b64("update-from-alice")));
            assertThat(a.next("ack").path("seq").asLong()).isEqualTo(1);
            JsonNode atBob = b.next("update");
            assertThat(atBob.path("seq").asLong()).isEqualTo(1);
            assertThat(unb64(atBob.path("data"))).isEqualTo("update-from-alice");

            b.send(Map.of("type", "update", "data", b64("update-from-bob")));
            assertThat(unb64(a.next("update").path("data"))).isEqualTo("update-from-bob");

            try (TestSocket c = join(doc, carol)) {
                JsonNode initC = c.next("init");
                assertThat(initC.path("canEdit").asBoolean()).isFalse();
                assertThat(initC.path("seq").asLong()).isEqualTo(2);
                assertThat(initC.path("updates")).hasSize(2);
                assertThat(unb64(initC.path("updates").get(0).path("data"))).isEqualTo("update-from-alice");
                assertThat(unb64(initC.path("updates").get(1).path("data"))).isEqualTo("update-from-bob");

                // Readers see edits but can't make them.
                c.send(Map.of("type", "update", "data", b64("from-reader")));
                assertThat(c.next("error").path("code").asText()).isEqualTo("READ_ONLY");
                assertThat(a.receives("update", 300)).isFalse();

                // Nobody receives another user's token.
                String everythingCarolSaw = String.join("", c.rawMessages());
                assertThat(everythingCarolSaw).doesNotContain(alice.token()).doesNotContain(bob.token());
            }
            assertThat(String.join("", b.rawMessages())).doesNotContain(alice.token());
        }
    }

    @Test
    void saveCompactsTheLogAndPersistsWithTheEditorsToken() throws Exception {
        User alice = User.create("alice");
        User bob = User.create("bob");
        UUID doc = DOCUMENTS.newDocument("v0");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        DOCUMENTS.grant(doc, bob.token(), "EDITOR");

        try (TestSocket a = join(doc, alice); TestSocket b = join(doc, bob)) {
            a.next("init");
            b.next("init");
            for (int i = 1; i <= 3; i++) {
                a.send(Map.of("type", "update", "data", b64("u" + i)));
                a.next("ack");
            }
            b.send(Map.of("type", "save", "text", "v1 text", "snapshot", b64("merged-1-to-3"), "upToSeq", 3));
            JsonNode savedAtA = a.next("saved");
            assertThat(savedAtA.path("revision").asLong()).isEqualTo(1);
            assertThat(b.next("saved").path("seq").asLong()).isEqualTo(3);

            StubDocumentService.Save save = DOCUMENTS.saves().stream().filter(s -> s.documentId().equals(doc))
                    .reduce((x, y) -> y).orElseThrow();
            assertThat(save.content()).isEqualTo("v1 text");
            assertThat(save.baseRevision()).isZero();
            assertThat(save.token()).isEqualTo(bob.token());
            assertThat(DOCUMENTS.content(doc)).isEqualTo("v1 text");

            a.send(Map.of("type", "update", "data", b64("u4")));
            a.next("ack");
            try (TestSocket late = join(doc, alice)) {
                JsonNode init = late.next("init");
                assertThat(init.path("updates")).hasSize(2);
                assertThat(init.path("updates").get(0).path("seq").asLong()).isEqualTo(3);
                assertThat(unb64(init.path("updates").get(0).path("data"))).isEqualTo("merged-1-to-3");
                assertThat(unb64(init.path("updates").get(1).path("data"))).isEqualTo("u4");
            }

            // Saving the same text again doesn't call document-service.
            int before = DOCUMENTS.saves().size();
            b.send(Map.of("type", "save", "text", "v1 text", "upToSeq", 4));
            b.next("saved");
            assertThat(DOCUMENTS.saves()).hasSize(before);
        }
    }

    @Test
    void outsideEditIsReplacedAndTheRoomIsTold() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("start");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            a.send(Map.of("type", "update", "data", b64("u1")));
            a.next("ack");
            DOCUMENTS.failNextSave(doc, 409, 7);
            a.send(Map.of("type", "save", "text", "session text", "upToSeq", 1));
            assertThat(a.next("notice").path("message").asText()).contains("changed outside this session");
            assertThat(a.next("saved").path("revision").asLong()).isEqualTo(8);
            assertThat(DOCUMENTS.content(doc)).isEqualTo("session text");
        }
    }

    @Test
    void contentRejectedByDocumentServiceIsReportedAndNotSaved() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("{}");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            a.send(Map.of("type", "update", "data", b64("u1")));
            a.next("ack");
            DOCUMENTS.failNextSave(doc, 400, 0);
            a.send(Map.of("type", "save", "text", "{\"half\":", "upToSeq", 1));
            JsonNode status = a.next("save-status");
            assertThat(status.path("status").asText()).isEqualTo("rejected");
            assertThat(status.path("code").asText()).isEqualTo("INVALID_CONTENT");
            assertThat(DOCUMENTS.content(doc)).isEqualTo("{}");
        }
    }

    @Test
    void readersCannotSave() throws Exception {
        User carol = User.create("carol");
        UUID doc = DOCUMENTS.newDocument("x");
        DOCUMENTS.grant(doc, carol.token(), "READER");
        try (TestSocket c = join(doc, carol)) {
            c.next("init");
            c.send(Map.of("type", "save", "text", "vandalised", "upToSeq", 0));
            assertThat(c.next("error").path("code").asText()).isEqualTo("READ_ONLY");
            assertThat(DOCUMENTS.content(doc)).isEqualTo("x");
        }
    }

    @Test
    void longLogTriggersACompactionRequest() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            for (int i = 0; i < 11; i++) {
                a.send(Map.of("type", "update", "data", b64("u" + i)));
                a.next("ack");
            }
            a.next("compact");
        }
    }

    @Test
    void oversizedUpdateIsRefused() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            a.send(Map.of("type", "awareness", "clientId", 1, "data", b64("x".repeat(20_000))));
            assertThat(a.next("error").path("code").asText()).isEqualTo("TOO_LARGE");
        }
    }

    // ---- presence -------------------------------------------------------------------------------

    @Test
    void awarenessIsRelayedAndLeavingIsAnnounced() throws Exception {
        User alice = User.create("alice");
        User carol = User.create("carol");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        DOCUMENTS.grant(doc, carol.token(), "READER");
        try (TestSocket c = join(doc, carol)) {
            c.next("init");
            try (TestSocket a = join(doc, alice)) {
                a.next("init");
                a.send(Map.of("type", "awareness", "clientId", 42, "data", b64("cursor at 3")));
                assertThat(unb64(c.next("awareness").path("data"))).isEqualTo("cursor at 3");
            }
            assertThat(c.next("leave").path("clientId").asLong()).isEqualTo(42);
        }
    }

    // ---- access changes mid-session -------------------------------------------------------------

    @Test
    void revokedAccessClosesTheSocketAndDowngradeIsAnnounced() throws Exception {
        User bob = User.create("bob");
        User carol = User.create("carol");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, bob.token(), "EDITOR");
        DOCUMENTS.grant(doc, carol.token(), "EDITOR");
        try (TestSocket b = join(doc, bob); TestSocket c = join(doc, carol)) {
            b.next("init");
            c.next("init");
            DOCUMENTS.grant(doc, bob.token(), "READER");
            DOCUMENTS.revoke(doc, carol.token());
            handler.housekeeping();
            assertThat(b.next("access").path("canEdit").asBoolean()).isFalse();
            b.send(Map.of("type", "update", "data", b64("after downgrade")));
            assertThat(b.next("error").path("code").asText()).isEqualTo("READ_ONLY");
            assertThat(c.awaitClose().getCode()).isEqualTo(4403);
        }
    }

    @Test
    void reauthWithAnotherUsersTokenIsRefused() throws Exception {
        User alice = User.create("alice");
        UUID doc = DOCUMENTS.newDocument("");
        DOCUMENTS.grant(doc, alice.token(), "OWNER");
        try (TestSocket a = join(doc, alice)) {
            a.next("init");
            a.send(Map.of("type", "auth", "token", TestTokens.access(alice.id(), "alice")));
            a.next("auth-ok");
            a.send(Map.of("type", "auth", "token", User.create("mallory").token()));
            assertThat(a.awaitClose().getCode()).isEqualTo(4401);
        }
    }

    // ---- operations -----------------------------------------------------------------------------

    @Test
    void healthIsPublicAndMinimal() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/actuator/health")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
        HttpResponse<String> env = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/actuator/env")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(env.statusCode()).isEqualTo(404);
    }
}
