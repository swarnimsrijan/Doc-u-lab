package com.docdost.user_service.service;

import com.docdost.user_service.dto.responses.UserResponse;

import java.util.UUID;

public interface UserService {
    UserResponse getUser(UUID userId);
}
