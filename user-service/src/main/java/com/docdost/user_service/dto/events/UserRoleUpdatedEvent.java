package com.docdost.user_service.dto.events;

import com.docdost.user_service.enums.GlobalUserRoles;
import lombok.Builder;

import java.util.UUID;

/** Payload of {@code user.role.updated}: the role before and after an admin changed it. */
@Builder
public record UserRoleUpdatedEvent(UUID userId, GlobalUserRoles oldRole, GlobalUserRoles newRole) {
}
