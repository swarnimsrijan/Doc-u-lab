package com.doculab.notification_service.dto.response;

import lombok.Builder;

@Builder
public record UnreadCountResponse(long unread) {
}
