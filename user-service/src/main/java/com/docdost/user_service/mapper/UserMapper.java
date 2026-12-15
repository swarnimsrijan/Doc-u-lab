package com.docdost.user_service.mapper;

import com.docdost.user_service.dto.responses.AdminUserResponse;
import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.dto.responses.UserSummaryResponse;
import com.docdost.user_service.entity.User;

public final class UserMapper {

    private UserMapper() {}

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getUserId(),
                user.getEmail(),
                user.getUsername(),
                user.getRole().name(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }

    public static UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(user.getUserId(), user.getUsername());
    }

    public static AdminUserResponse toAdmin(User user) {
        return new AdminUserResponse(user.getUserId(), user.getEmail(), user.getUsername(), user.getRole().name(),
                user.isBlocked(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
