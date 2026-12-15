package com.docdost.user_service.dto.responses;

import java.util.UUID;

/** What any signed-in user may see about another user (no email). */
public record UserSummaryResponse(UUID userId, String username) {
}
