package com.doculab.notification_service.exceptions;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** Base class for errors that map to a specific HTTP status and error code. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final Map<String, Object> details;

    public ApiException(HttpStatus status, String errorCode, String message) {
        this(status, errorCode, message, null);
    }

    public ApiException(HttpStatus status, String errorCode, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.details = details;
    }
}
