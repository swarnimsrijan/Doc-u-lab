package com.docdost.user_service.exceptions.types;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Base class for errors that map to a specific HTTP status and error code. */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
