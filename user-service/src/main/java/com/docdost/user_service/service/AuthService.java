package com.docdost.user_service.service;

import com.docdost.user_service.dto.requests.LogInRequest;
import com.docdost.user_service.dto.requests.RegisterRequest;
import com.docdost.user_service.dto.responses.AuthResponse;
import com.docdost.user_service.dto.responses.UserAvailabilityResponse;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LogInRequest request);
    AuthResponse refreshToken(String refreshToken);
    UserAvailabilityResponse checkUsernameAvailability(String username);
    // TODO: forgot/reset password once the notification service can send email.
    // TODO: SSO (Google) login.
}
