package com.docdost.user_service.controller;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.dto.requests.LogInRequest;
import com.docdost.user_service.dto.requests.RefreshTokenRequest;
import com.docdost.user_service.dto.requests.RegisterRequest;
import com.docdost.user_service.dto.responses.ApiResponse;
import com.docdost.user_service.dto.responses.AuthResponse;
import com.docdost.user_service.dto.responses.UserAvailabilityResponse;
import com.docdost.user_service.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Constants.AUTH_BASE)
@RequiredArgsConstructor
@Validated
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(Constants.SUCCESS_USER_REGISTER, authService.register(request)));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LogInRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_USER_LOGIN, authService.login(request));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_TOKEN_REFRESH, authService.refreshToken(request.getRefreshToken()));
    }

    @GetMapping("/username-availability")
    public ApiResponse<UserAvailabilityResponse> usernameAvailability(@RequestParam @NotBlank String username) {
        return ApiResponse.ok(null, authService.checkUsernameAvailability(username));
    }
}
