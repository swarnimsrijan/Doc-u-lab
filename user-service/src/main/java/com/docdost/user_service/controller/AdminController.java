package com.docdost.user_service.controller;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.dto.requests.RoleUpdateRequest;
import com.docdost.user_service.dto.responses.AdminUserResponse;
import com.docdost.user_service.dto.responses.ApiResponse;
import com.docdost.user_service.dto.responses.PageResponse;
import com.docdost.user_service.dto.responses.RoleUpdateResponse;
import com.docdost.user_service.security.AuthenticatedUser;
import com.docdost.user_service.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(Constants.ADMIN_USERS_BASE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    @GetMapping
    public ApiResponse<PageResponse<AdminUserResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        // Fixed ordering: client-chosen sort keys could order by columns such as the password hash.
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return ApiResponse.ok(Constants.SUCCESS_USER_FETCHED, adminService.listUsers(newestFirst));
    }

    @PutMapping("/{userId}/role")
    public ApiResponse<RoleUpdateResponse> updateRole(@AuthenticationPrincipal AuthenticatedUser admin,
                                                      @PathVariable UUID userId,
                                                      @Valid @RequestBody RoleUpdateRequest request) {
        return ApiResponse.ok(Constants.SUCCESS_ROLE_UPDATE, adminService.updateRole(admin.userId(), userId, request.getRole()));
    }

    @PostMapping("/{userId}/block")
    public ApiResponse<AdminUserResponse> block(@AuthenticationPrincipal AuthenticatedUser admin, @PathVariable UUID userId) {
        return ApiResponse.ok(Constants.SUCCESS_USER_BLOCKED, adminService.block(admin.userId(), userId));
    }

    @PostMapping("/{userId}/unblock")
    public ApiResponse<AdminUserResponse> unblock(@AuthenticationPrincipal AuthenticatedUser admin, @PathVariable UUID userId) {
        return ApiResponse.ok(Constants.SUCCESS_USER_UNBLOCKED, adminService.unblock(admin.userId(), userId));
    }
}
