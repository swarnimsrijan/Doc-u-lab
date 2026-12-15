package com.docdost.user_service.exceptions.types;

import com.docdost.user_service.common.Constants;
import org.springframework.http.HttpStatus;

public class UserBlockedException extends ApiException {
    public UserBlockedException() {
        super(HttpStatus.FORBIDDEN, Constants.EX_USER_BLOCKED, Constants.ERROR_USER_BLOCKED);
    }
}
