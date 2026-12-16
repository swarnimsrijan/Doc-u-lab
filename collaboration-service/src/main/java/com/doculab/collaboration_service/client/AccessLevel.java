package com.doculab.collaboration_service.client;

/** Mirror of document-service's access levels, lowest first. */
public enum AccessLevel {
    READER,
    EDITOR,
    OWNER,
    ADMIN;

    public boolean canEdit() {
        return compareTo(EDITOR) >= 0;
    }
}
