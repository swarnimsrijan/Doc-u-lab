package com.doculab.audit_service.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Set;

/**
 * @param eventsEnabled        consume from Kafka (EVENTS_ENABLED); off, the service only serves the API
 * @param retryAttempts        retries of a failing message before it goes to {@code audit-service.DLT}
 * @param retryInitialInterval first retry delay, doubled each time up to {@code retryMaxInterval}
 * @param redactedFields       top-level fields of event data that are never stored (e.g. email)
 */
@Validated
@ConfigurationProperties(prefix = "doculab.audit")
public record AuditProperties(boolean eventsEnabled,
                              @Min(0) int retryAttempts,
                              @NotNull Duration retryInitialInterval,
                              @NotNull Duration retryMaxInterval,
                              Set<String> redactedFields) {

    public AuditProperties {
        redactedFields = redactedFields == null ? Set.of() : Set.copyOf(redactedFields);
    }
}
