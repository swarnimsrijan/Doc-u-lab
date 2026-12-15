package com.docdost.user_service.exceptions.types;

import com.docdost.user_service.common.Constants;
import org.springframework.http.HttpStatus;

public class EmailAlreadyUsedException extends ApiException {
    public EmailAlreadyUsedException() {
        super(HttpStatus.CONFLICT, Constants.EX_EMAIL_TAKEN, Constants.ERROR_USER_ALREADY_EXISTS);
    }
}
