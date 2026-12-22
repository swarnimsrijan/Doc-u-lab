package com.doculab.notification_service.dto.event;

import lombok.Builder;

import java.util.UUID;

/** Data of {@code user.registered} and {@code user.updated}. */
@Builder
public record UserPayload(UUID userId, String username, String email) {
    public UserPayload {
        Payloads.required(userId, "userId");
        Payloads.required(username, "username");
        Payloads.required(email, "email");
    }

    @Override
    public String toString() {
        return "UserPayload[userId=" + userId + "]";
    }
}
