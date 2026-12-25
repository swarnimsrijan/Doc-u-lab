package com.docdost.user_service.service;

import com.docdost.user_service.dto.responses.AdminUserResponse;
import com.docdost.user_service.dto.responses.PageResponse;
import com.docdost.user_service.dto.responses.RoleUpdateResponse;
import com.docdost.user_service.enums.GlobalUserRoles;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Platform administration. Callers must already be authorised as ADMIN. */
public interface AdminService {
    PageResponse<AdminUserResponse> listUsers(Pageable pageable);
    RoleUpdateResponse updateRole(UUID actorId, UUID targetId, GlobalUserRoles newRole);
    /** Blocks the user and revokes their refresh tokens. */
    AdminUserResponse block(UUID actorId, UUID targetId);
    AdminUserResponse unblock(UUID actorId, UUID targetId);
}
