package com.doculab.comment_service.enums;

/** Mirror of document-service's access levels, lowest first. */
public enum AccessLevel {
    READER,
    EDITOR,
    OWNER,
    ADMIN;

    public boolean atLeast(AccessLevel required) {
        return compareTo(required) >= 0;
    }
}
