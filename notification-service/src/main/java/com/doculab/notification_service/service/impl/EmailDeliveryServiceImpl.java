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
import com.doculab.notification_service.service.EmailDeliveryService;
import com.doculab.notification_service.service.email.EmailContext;
import com.doculab.notification_service.service.email.EmailMessage;
import com.doculab.notification_service.service.email.EmailTemplate;
import com.doculab.notification_service.service.email.MailGateway;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class EmailDeliveryServiceImpl implements EmailDeliveryService {

    private final EmailDeliveryDao deliveries;
    private final NotificationDao notifications;
    private final UserDirectoryDao directory;
    private final MailGateway mail;
    private final EmailProperties properties;
    private final Clock clock;
    private final Map<NotificationType, EmailTemplate> templates = new EnumMap<>(NotificationType.class);
    private final Counter sent;
    private final Counter failed;

    public EmailDeliveryServiceImpl(EmailDeliveryDao deliveries, NotificationDao notifications, UserDirectoryDao directory,
                                    MailGateway mail, List<EmailTemplate> templates, EmailProperties properties,
                                    Clock clock, MeterRegistry meters) {
        this.deliveries = deliveries;
        this.notifications = notifications;
        this.directory = directory;
        this.mail = mail;
        this.properties = properties;
        this.clock = clock;
        for (EmailTemplate template : templates) {
            template.types().forEach(type -> {
                if (this.templates.putIfAbsent(type, template) != null) {
                    throw new IllegalStateException("two email templates for " + type);
                }
            });
        }
        for (NotificationType type : NotificationType.values()) {
            if (!this.templates.containsKey(type)) {
                throw new IllegalStateException("no email template for " + type);
            }
        }
        this.sent = Counter.builder("doculab.notifications.email.sent").register(meters);
        this.failed = Counter.builder("doculab.notifications.email.failed")
                .description("deliveries given up after the maximum attempts").register(meters);
    }

    @Override
    public void enqueue(Notification notification) {
        Instant now = clock.instant();
        deliveries.save(EmailDelivery.builder()
                .deliveryId(UUID.randomUUID())
                .notificationId(notification.getNotificationId())
                .status(EmailStatus.PENDING)
                .attempts(0)
                .nextAttemptAt(now)
                .createdAt(now)
                .build());
    }

    @Override
    @Transactional
    @Scheduled(fixedDelayString = "${doculab.notifications.email.poll-interval:PT10S}",
            initialDelayString = "${doculab.notifications.email.poll-interval:PT10S}")
    public int sendDue() {
        if (!properties.enabled()) {
            return 0;
        }
        int count = 0;
        for (EmailDelivery delivery : deliveries.lockDue(clock.instant(), properties.batchSize())) {
            if (attempt(delivery)) {
                count++;
            }
        }
        return count;
    }

    private boolean attempt(EmailDelivery delivery) {
        Optional<Notification> notification = notifications.find(delivery.getNotificationId());
        if (notification.isEmpty()) { // cascade-deleted meanwhile
            return false;
        }
        Optional<KnownUser> recipient = directory.find(notification.get().getRecipientId());
        if (recipient.isEmpty()) {
            // user.registered may still be on its way (different topic): try again later.
            failure(delivery, "recipient address not known yet");
            return false;
        }
        try {
            mail.send(render(notification.get(), recipient.get()));
        } catch (RuntimeException e) {
            // The type only: SMTP errors can echo addresses.
            failure(delivery, "send failed: " + e.getClass().getSimpleName());
            return false;
        }
        Instant now = clock.instant();
        deliveries.save(delivery.toBuilder().status(EmailStatus.SENT).attempts(delivery.getAttempts() + 1)
                .sentAt(now).lastError(null).build());
        sent.increment();
        return true;
    }

    private EmailMessage render(Notification n, KnownUser recipient) {
        String actorName = n.getActorId() == null ? null
                : directory.find(n.getActorId()).map(KnownUser::getUsername).orElse(null);
        String link = properties.appUrl().replaceAll("/+$", "")
                + (n.getDocumentId() == null ? "/documents" : "/documents/" + n.getDocumentId());
        EmailMessage message = templates.get(n.getType()).render(EmailContext.builder()
                .notification(n).recipientName(recipient.getUsername()).actorName(actorName).documentLink(link).build());
        return message.toBuilder().to(recipient.getEmail()).build();
    }

    private void failure(EmailDelivery delivery, String reason) {
        int attempts = delivery.getAttempts() + 1;
        Instant now = clock.instant();
        EmailDelivery.EmailDeliveryBuilder next = delivery.toBuilder().attempts(attempts).lastError(reason);
        if (attempts >= properties.maxAttempts()) {
            deliveries.save(next.status(EmailStatus.FAILED).build());
            failed.increment();
            log.warn("Email delivery {} failed after {} attempts: {}", delivery.getDeliveryId(), attempts, reason);
        } else {
            deliveries.save(next.nextAttemptAt(now.plus(backoff(attempts))).build());
            log.info("Email delivery {} attempt {} failed, will retry: {}", delivery.getDeliveryId(), attempts, reason);
        }
    }

    /** initial, 2x, 4x, … capped at the maximum. */
    Duration backoff(int attempts) {
        Duration wait = properties.initialBackoff();
        for (int i = 1; i < attempts && wait.compareTo(properties.maxBackoff()) < 0; i++) {
            wait = wait.multipliedBy(2);
        }
        return wait.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : wait;
    }
}
