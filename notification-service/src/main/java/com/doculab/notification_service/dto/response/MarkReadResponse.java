package com.doculab.notification_service.dto.response;

import lombok.Builder;

/** How many were marked by this call, and how many unread remain. */
@Builder
public record MarkReadResponse(int marked, long unread) {
}
