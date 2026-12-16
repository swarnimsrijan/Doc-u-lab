package com.docdost.user_service.exceptions.types;

import org.springframework.http.HttpStatus;

/** Wrong current password when re-authenticating a profile change. 403, not 401: the token is fine. */
public class IncorrectPasswordException extends ApiException {
    public IncorrectPasswordException() {
        super(HttpStatus.FORBIDDEN, "INCORRECT_PASSWORD", "Current password is incorrect.");
    }
}
