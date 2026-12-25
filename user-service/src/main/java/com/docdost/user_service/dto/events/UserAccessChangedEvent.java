package com.docdost.user_service.dto.events;

import lombok.Builder;

import java.util.UUID;

/** Payload of {@code user.blocked} and {@code user.unblocked}: who was blocked or let back in. */
@Builder
public record UserAccessChangedEvent(UUID userId) {
}
