package com.docdost.user_service.controller;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.dto.responses.ApiResponse;
import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.security.AuthenticatedUser;
import com.docdost.user_service.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(Constants.USER_BASE)
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(Constants.SUCCESS_USER_FETCHED, userService.getUser(user.userId()));
    }
}
