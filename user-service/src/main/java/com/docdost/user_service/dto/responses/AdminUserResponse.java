package com.docdost.user_service.dto.responses;

import java.time.Instant;
import java.util.UUID;

public record AdminUserResponse(
        UUID userId,
        String email,
        String username,
        String role,
        boolean blocked,
        Instant createdAt,
        Instant updatedAt) {
}
