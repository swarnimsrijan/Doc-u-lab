package com.doculab.notification_service.integration;

import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.EmailDeliveryService;
import com.doculab.notification_service.service.NotificationService;
import com.doculab.notification_service.support.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Real SMTP with a password (Mailpit, the same image as compose), checked through Mailpit's API. */
@SpringBootTest(properties = {
        "doculab.notifications.email.enabled=true",
        "doculab.notifications.email.poll-interval=PT1H",   // the test runs the job itself
        "doculab.notifications.email.max-attempts=2"
})
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Testcontainers
class EmailDeliveryIT {

    static final String SMTP_PASSWORD = "test-only-smtp-password";

    @Container
    static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.35.1")
            .withEnv("MP_SMTP_AUTH", "doculab:" + SMTP_PASSWORD)
            .withEnv("MP_SMTP_AUTH_ALLOW_INSECURE", "true")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/livez").forPort(8025));

    @DynamicPropertySource
    static void smtp(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
        registry.add("spring.mail.username", () -> "doculab");
        registry.add("spring.mail.password", () -> SMTP_PASSWORD);
    }

    @Autowired NotificationService notifications;
    @Autowired EmailDeliveryService emails;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();

    @BeforeEach
    void clean() throws Exception {
        jdbc.update("DELETE FROM notifications");
        jdbc.update("DELETE FROM known_users");
        jdbc.update("INSERT INTO known_users VALUES (?, 'alice', 'alice@example.com', now())", alice);
        HttpClient.newHttpClient().send(HttpRequest.newBuilder(mailpit("/api/v1/messages")).DELETE().build(),
                HttpResponse.BodyHandlers.discarding());
    }

    static URI mailpit(String path) {
        return URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
    }

    JsonNode get(String path) throws Exception {
        return json.readTree(HttpClient.newHttpClient().send(HttpRequest.newBuilder(mailpit(path)).build(),
                HttpResponse.BodyHandlers.ofString()).body());
    }

    void share(UUID recipient) {
        notifications.record(Notification.builder().recipientId(recipient).type(NotificationType.DOCUMENT_SHARED)
                .actorId(alice).documentId(doc).documentTitle("Plan").sourceEventId(UUID.randomUUID()).build());
    }

    String status() {
        return jdbc.queryForObject("SELECT status FROM email_deliveries", String.class);
    }

    @Test
    void aNewNotificationIsEmailedOverAuthenticatedSmtp() throws Exception {
        jdbc.update("INSERT INTO known_users VALUES (?, 'bob', 'bob@example.com', now())", bob);
        share(bob);
        assertThat(status()).isEqualTo("PENDING");

        assertThat(emails.sendDue()).isEqualTo(1);

        assertThat(status()).isEqualTo("SENT");
        JsonNode list = get("/api/v1/messages");
        assertThat(list.get("total").asInt()).isEqualTo(1);
        JsonNode summary = list.at("/messages/0");
        assertThat(summary.at("/To/0/Address").asText()).isEqualTo("bob@example.com");
        assertThat(summary.get("Subject").asText()).isEqualTo("alice shared \u201cPlan\u201d with you");
        JsonNode message = get("/api/v1/message/" + summary.get("ID").asText());
        assertThat(message.get("Text").asText()).contains("Hi bob,").contains("http://localhost:5173/documents/" + doc);
        assertThat(message.at("/From/Address").asText()).isEqualTo("no-reply@doculab.local");
        // Sent once: the next run has nothing to do.
        assertThat(emails.sendDue()).isZero();
    }

    @Test
    void anUnknownAddressIsRetriedAndThenGivenUp() throws Exception {
        share(bob); // bob's user.registered hasn't arrived

        assertThat(emails.sendDue()).isZero();
        assertThat(status()).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT next_attempt_at > now() FROM email_deliveries", Boolean.class)).isTrue();

        jdbc.update("UPDATE email_deliveries SET next_attempt_at = now() - interval '1 second'");
        emails.sendDue();
        assertThat(status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT last_error FROM email_deliveries", String.class))
                .isEqualTo("recipient address not known yet");
        assertThat(get("/api/v1/messages").get("total").asInt()).isZero();
    }
}
