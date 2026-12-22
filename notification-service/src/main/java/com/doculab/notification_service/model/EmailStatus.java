package com.doculab.notification_service.model;

public enum EmailStatus {
    /** Waiting for its next attempt. */
    PENDING,
    SENT,
    /** Gave up after the maximum attempts. */
    FAILED
}
