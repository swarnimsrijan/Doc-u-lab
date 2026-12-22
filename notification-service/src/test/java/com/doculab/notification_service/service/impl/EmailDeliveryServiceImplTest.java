package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.config.EmailProperties;
import com.doculab.notification_service.dao.EmailDeliveryDao;
import com.doculab.notification_service.dao.NotificationDao;
import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.model.EmailDelivery;
import com.doculab.notification_service.model.EmailStatus;
import com.doculab.notification_service.model.KnownUser;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.email.EmailMessage;
import com.doculab.notification_service.service.email.EmailTemplate;
import com.doculab.notification_service.service.email.MailGateway;
import com.doculab.notification_service.service.email.impl.CommentEmailTemplate;
import com.doculab.notification_service.service.email.impl.SharedEmailTemplate;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class EmailDeliveryServiceImplTest {

    static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    final EmailDeliveryDao deliveries = mock(EmailDeliveryDao.class);
    final NotificationDao notifications = mock(NotificationDao.class);
    final UserDirectoryDao directory = mock(UserDirectoryDao.class);
    final MailGateway mail = mock(MailGateway.class);
    final EmailProperties properties = new EmailProperties(true, "Doc-u-lab <no-reply@doculab.local>",
            "http://localhost:5173/", 20, 3, Duration.ofSeconds(30), Duration.ofMinutes(2));
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    EmailDeliveryServiceImpl service;

    final UUID bob = UUID.randomUUID();
    final UUID alice = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();
    final Notification notification = Notification.builder().notificationId(UUID.randomUUID()).recipientId(bob)
            .type(NotificationType.MENTION).actorId(alice).documentId(doc).documentTitle("Plan")
            .excerpt("the secret excerpt").sourceEventId(UUID.randomUUID()).createdAt(NOW).build();

    @BeforeEach
    void setUp() {
        service = new EmailDeliveryServiceImpl(deliveries, notifications, directory, mail,
                List.of(new SharedEmailTemplate(), new CommentEmailTemplate()), properties,
                Clock.fixed(NOW, ZoneOffset.UTC), meters);
        when(notifications.find(notification.getNotificationId())).thenReturn(Optional.of(notification));
        when(directory.find(alice)).thenReturn(Optional.of(user(alice, "alice", "alice@example.com")));
    }

    static KnownUser user(UUID id, String name, String email) {
        return KnownUser.builder().userId(id).username(name).email(email).updatedAt(NOW).build();
    }

    EmailDelivery pending(int attempts) {
        return EmailDelivery.builder().deliveryId(UUID.randomUUID()).notificationId(notification.getNotificationId())
                .status(EmailStatus.PENDING).attempts(attempts).nextAttemptAt(NOW).createdAt(NOW).build();
    }

    EmailDelivery saved() {
        ArgumentCaptor<EmailDelivery> captor = ArgumentCaptor.forClass(EmailDelivery.class);
        verify(deliveries).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void sendsTheRenderedEmailAndMarksItSent() {
        when(directory.find(bob)).thenReturn(Optional.of(user(bob, "bob", "bob@example.com")));
        when(deliveries.lockDue(NOW, 20)).thenReturn(List.of(pending(0)));

        assertThat(service.sendDue()).isEqualTo(1);

        ArgumentCaptor<EmailMessage> message = ArgumentCaptor.forClass(EmailMessage.class);
        verify(mail).send(message.capture());
        assertThat(message.getValue().to()).isEqualTo("bob@example.com");
        assertThat(message.getValue().subject()).isEqualTo("alice mentioned you in a comment on \u201cPlan\u201d");
        assertThat(message.getValue().body()).contains("Hi bob,").contains("http://localhost:5173/documents/" + doc)
                .doesNotContain("secret excerpt");
        assertThat(saved().getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(meters.counter("doculab.notifications.email.sent").count()).isEqualTo(1);
    }

    @Test
    void anUnknownRecipientIsRetriedLater() {
        when(directory.find(bob)).thenReturn(Optional.empty());
        when(deliveries.lockDue(NOW, 20)).thenReturn(List.of(pending(0)));

        assertThat(service.sendDue()).isZero();

        EmailDelivery d = saved();
        assertThat(d.getStatus()).isEqualTo(EmailStatus.PENDING);
        assertThat(d.getAttempts()).isEqualTo(1);
        assertThat(d.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(30));
        verifyNoInteractions(mail);
    }

    @Test
    void smtpFailuresBackOffThenGiveUpWithoutRecordingTheAddress() {
        when(directory.find(bob)).thenReturn(Optional.of(user(bob, "bob", "bob@example.com")));
        doThrow(new MailSendException("550 rejected bob@example.com")).when(mail).send(any());
        when(deliveries.lockDue(NOW, 20)).thenReturn(List.of(pending(2)));

        service.sendDue();

        EmailDelivery d = saved();
        assertThat(d.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(d.getAttempts()).isEqualTo(3);
        assertThat(d.getLastError()).isEqualTo("send failed: MailSendException").doesNotContain("bob@");
        assertThat(meters.counter("doculab.notifications.email.failed").count()).isEqualTo(1);
    }

    @Test
    void backoffDoublesUpToTheCap() {
        assertThat(List.of(1, 2, 3, 4, 10).stream().map(service::backoff)).containsExactly(
                Duration.ofSeconds(30), Duration.ofSeconds(60), Duration.ofMinutes(2), Duration.ofMinutes(2), Duration.ofMinutes(2));
    }

    @Test
    void disabledSendsNothing() {
        EmailDeliveryServiceImpl off = new EmailDeliveryServiceImpl(deliveries, notifications, directory, mail,
                List.of(new SharedEmailTemplate(), new CommentEmailTemplate()),
                new EmailProperties(false, "x@y", "http://x", 20, 3, Duration.ofSeconds(1), Duration.ofSeconds(1)),
                Clock.systemUTC(), meters);
        assertThat(off.sendDue()).isZero();
        verify(deliveries, never()).lockDue(any(), anyInt());
    }

    @Test
    void everyNotificationTypeNeedsATemplate() {
        assertThatThrownBy(() -> new EmailDeliveryServiceImpl(deliveries, notifications, directory, mail,
                List.<EmailTemplate>of(new SharedEmailTemplate()), properties, Clock.systemUTC(), new SimpleMeterRegistry()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no email template");
    }
}
