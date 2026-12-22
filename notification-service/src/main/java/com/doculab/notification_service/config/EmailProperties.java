package com.doculab.notification_service.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param enabled         queue and send emails (EMAIL_ENABLED); off, notifications are in-app only
 * @param from            sender address
 * @param appUrl          where links in emails point (the web UI)
 * @param batchSize       emails per run of the sender job
 * @param maxAttempts     attempts before a delivery is marked FAILED
 * @param initialBackoff  wait after the first failure, doubled each time up to {@code maxBackoff}
 */
@Validated
@ConfigurationProperties(prefix = "doculab.notifications.email")
public record EmailProperties(boolean enabled,
                              @NotBlank String from,
                              @NotBlank String appUrl,
                              @Min(1) int batchSize,
                              @Min(1) int maxAttempts,
                              @NotNull Duration initialBackoff,
                              @NotNull Duration maxBackoff) {
}
