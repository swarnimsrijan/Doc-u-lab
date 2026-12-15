package com.docdost.user_service.exceptions.types;

import com.docdost.user_service.common.Constants;
import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ApiException {
    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, Constants.EX_INVALID_CREDENTIALS, Constants.ERROR_INVALID_CREDENTIALS);
    }
}
