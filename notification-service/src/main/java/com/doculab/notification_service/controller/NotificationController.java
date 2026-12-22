package com.doculab.notification_service.controller;

import com.doculab.notification_service.dto.request.MarkReadRequest;
import com.doculab.notification_service.dto.request.NotificationQuery;
import com.doculab.notification_service.dto.response.ApiResponse;
import com.doculab.notification_service.dto.response.MarkReadResponse;
import com.doculab.notification_service.dto.response.NotificationResponse;
import com.doculab.notification_service.dto.response.PageResponse;
import com.doculab.notification_service.dto.response.UnreadCountResponse;
import com.doculab.notification_service.security.AuthenticatedUser;
import com.doculab.notification_service.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** The caller's own notifications. There is no way to address anyone else's. */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    /** Newest first; {@code unreadOnly}, {@code page} (from 0) and {@code size} (1 to 50) are optional. */
    @GetMapping
    public ApiResponse<PageResponse<NotificationResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                                @Valid @ModelAttribute NotificationQuery query) {
        return ApiResponse.ok(null, notificationService.list(user, query));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(null, notificationService.unreadCount(user));
    }

    @PostMapping("/{notificationId}/read")
    public ApiResponse<MarkReadResponse> markRead(@AuthenticationPrincipal AuthenticatedUser user,
                                                  @PathVariable UUID notificationId) {
        return ApiResponse.ok("Marked as read.", notificationService.markRead(user, notificationId));
    }

    @PostMapping("/read")
    public ApiResponse<MarkReadResponse> markRead(@AuthenticationPrincipal AuthenticatedUser user,
                                                  @Valid @RequestBody MarkReadRequest request) {
        return ApiResponse.ok("Marked as read.", notificationService.markRead(user, request));
    }

    @PostMapping("/read-all")
    public ApiResponse<MarkReadResponse> markAllRead(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("All marked as read.", notificationService.markAllRead(user));
    }
}
