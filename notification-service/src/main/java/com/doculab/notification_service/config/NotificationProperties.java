package com.doculab.notification_service.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param eventsEnabled             consume from Kafka (EVENTS_ENABLED); off, the service only serves the API
 * @param processedEventRetention   how long handled event ids are kept for dedupe; longer than Kafka keeps messages
 * @param retryAttempts             retries of a failing message before it goes to its {@code .DLT} topic
 * @param retryInitialInterval      first retry delay, doubled each time up to {@code retryMaxInterval}
 */
@Validated
@ConfigurationProperties(prefix = "doculab.notifications")
public record NotificationProperties(boolean eventsEnabled,
                                     @NotNull Duration processedEventRetention,
                                     @Min(0) int retryAttempts,
                                     @NotNull Duration retryInitialInterval,
                                     @NotNull Duration retryMaxInterval) {
}
