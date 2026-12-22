package com.doculab.notification_service.service.email;

import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.email.impl.SharedEmailTemplate;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EmailTextTest {

    @Test
    void controlCharactersCantInjectHeadersOrLines() {
        Notification n = Notification.builder().recipientId(UUID.randomUUID()).type(NotificationType.DOCUMENT_SHARED)
                .documentTitle("Plan\r\nBcc: victim@example.com").sourceEventId(UUID.randomUUID()).build();

        EmailMessage m = new SharedEmailTemplate().render(EmailContext.builder().notification(n)
                .recipientName("bob").actorName("alice\n").documentLink("http://x/documents/1").build());

        assertThat(m.subject()).doesNotContain("\r").doesNotContain("\n")
                .isEqualTo("alice shared \u201cPlan  Bcc: victim@example.com\u201d with you");
    }

    @Test
    void longValuesAreCutAndMissingOnesFallBack() {
        assertThat(EmailText.clean("x".repeat(500), "?")).hasSize(121).endsWith("\u2026");
        assertThat(EmailText.clean(null, "Someone")).isEqualTo("Someone");
        assertThat(EmailText.clean(" \t ", "Someone")).isEqualTo("Someone");
    }
}
