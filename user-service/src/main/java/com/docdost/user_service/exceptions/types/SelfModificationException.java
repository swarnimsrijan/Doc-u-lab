package com.docdost.user_service.exceptions.types;

import org.springframework.http.HttpStatus;

/** An admin may not block or demote themselves (it could leave no admin at all). */
public class SelfModificationException extends ApiException {
    public SelfModificationException() {
        super(HttpStatus.CONFLICT, "SELF_MODIFICATION", "Admins cannot block or demote themselves.");
    }
}
