package com.doculab.audit_service.exceptions;

import org.springframework.http.HttpStatus;

public final class Errors {

    private Errors() {}

    public static ApiException auditEventNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "AUDIT_EVENT_NOT_FOUND", "Audit event not found.");
    }
}
