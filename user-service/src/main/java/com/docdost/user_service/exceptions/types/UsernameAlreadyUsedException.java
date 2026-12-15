package com.docdost.user_service.exceptions.types;

import com.docdost.user_service.common.Constants;
import org.springframework.http.HttpStatus;

public class UsernameAlreadyUsedException extends ApiException {
    public UsernameAlreadyUsedException() {
        super(HttpStatus.CONFLICT, Constants.EX_USERNAME_TAKEN, Constants.ERROR_USERNAME_TAKEN);
    }
}
