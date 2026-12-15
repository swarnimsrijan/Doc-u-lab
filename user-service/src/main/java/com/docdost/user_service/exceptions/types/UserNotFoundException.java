package com.docdost.user_service.exceptions.types;

import com.docdost.user_service.common.Constants;
import org.springframework.http.HttpStatus;

public class UserNotFoundException extends ApiException {
    public UserNotFoundException() {
        super(HttpStatus.NOT_FOUND, Constants.EX_USER_NOT_FOUND, Constants.ERROR_USER_NOT_FOUND);
    }
}
