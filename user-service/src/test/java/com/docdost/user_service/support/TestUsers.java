package com.docdost.user_service.support;

import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;

import java.time.Instant;
import java.util.UUID;

public final class TestUsers {

    private TestUsers() {}

    public static User user(String username, String email) {
        User user = new User();
        user.setUserId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setPassword("$2a$10$hash");
        user.setRole(GlobalUserRoles.USER);
        user.setCreatedAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        return user;
    }
}
