package com.docdost.user_service.service;

import com.docdost.user_service.dto.requests.EmailUpdateRequest;
import com.docdost.user_service.dto.requests.PasswordUpdateRequest;
import com.docdost.user_service.dto.requests.UsernameUpdateRequest;
import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.dto.responses.UserSummaryResponse;

import java.util.UUID;

/** Operations a signed-in user performs on their own account, plus lookups of other users. */
public interface UserService {
    UserResponse getUser(UUID userId);
    UserSummaryResponse getSummary(UUID userId);
    /** Finds a user by email or username, e.g. to share a document with them. */
    UserSummaryResponse lookup(String identifier);
    UserResponse updateUsername(UUID userId, UsernameUpdateRequest request);
    UserResponse updateEmail(UUID userId, EmailUpdateRequest request);
    /** Changes the password and revokes every refresh token issued before. */
    UserResponse updatePassword(UUID userId, PasswordUpdateRequest request);
}
