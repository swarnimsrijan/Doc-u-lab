package com.doculab.notification_service.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;

/** Query parameters of the notification list. */
@Builder
public record NotificationQuery(Boolean unreadOnly, @Min(0) Integer page, @Min(1) @Max(MAX_SIZE) Integer size) {

    public static final int MAX_SIZE = 50;
    public static final int DEFAULT_SIZE = 20;

    public NotificationQuery {
        unreadOnly = unreadOnly != null && unreadOnly;
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
    }
}
