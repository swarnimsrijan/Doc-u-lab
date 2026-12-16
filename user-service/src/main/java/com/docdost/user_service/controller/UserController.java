package com.docdost.user_service.controller;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.dto.requests.EmailUpdateRequest;
import com.docdost.user_service.dto.requests.PasswordUpdateRequest;
import com.docdost.user_service.dto.requests.UsernameUpdateRequest;
import com.docdost.user_service.dto.responses.ApiResponse;
import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.dto.responses.UserSummaryResponse;
import com.docdost.user_service.security.AuthenticatedUser;
import com.docdost.user_service.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(Constants.USER_BASE)
@RequiredArgsConstructor
@Validated
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(Constants.SUCCESS_USER_FETCHED, userService.getUser(user.userId()));
    }

    @PutMapping("/me/username")
    public ApiResponse<UserResponse> updateUsername(@AuthenticationPrincipal AuthenticatedUser user,
                                                    @Valid @RequestBody UsernameUpdateRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_USER_UPDATE, userService.updateUsername(user.userId(), request));
    }

    @PutMapping("/me/email")
    public ApiResponse<UserResponse> updateEmail(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @Valid @RequestBody EmailUpdateRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_USER_UPDATE, userService.updateEmail(user.userId(), request));
    }

    @PutMapping("/me/password")
    public ApiResponse<UserResponse> updatePassword(@AuthenticationPrincipal AuthenticatedUser user,
                                                    @Valid @RequestBody PasswordUpdateRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_PASSWORD_UPDATE, userService.updatePassword(user.userId(), request));
    }

    /** Resolve an email or username to a user id, e.g. when sharing a document. */
    @GetMapping("/lookup")
    public ApiResponse<UserSummaryResponse> lookup(@RequestParam @NotBlank @Size(max = 255) String identifier) {
        return ApiResponse.ok(Constants.SUCCESS_USER_FETCHED, userService.lookup(identifier));
    }

    @GetMapping("/{userId}")
    public ApiResponse<UserSummaryResponse> get(@PathVariable UUID userId) {
        return ApiResponse.ok(Constants.SUCCESS_USER_FETCHED, userService.getSummary(userId));
    }
}
