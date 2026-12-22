package com.doculab.notification_service.exceptions;

import org.springframework.http.HttpStatus;

public final class Errors {

    private Errors() {}

    /** Also used for someone else's notification, so ids can't be probed. */
    public static ApiException notificationNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "Notification not found.");
    }
}
