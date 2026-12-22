package com.docdost.user_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code user.updated}: the current username and email, sent when either changes. */
@Builder
public record UserUpdatedEvent(UUID userId, String username, String email) {
}
