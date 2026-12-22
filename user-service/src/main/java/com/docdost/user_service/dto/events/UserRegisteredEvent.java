package com.docdost.user_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code user.registered}. See KafkaTopics.md. Carries the email for notifications only. */
@Builder
public record UserRegisteredEvent(UUID userId, String username, String email) {
}
