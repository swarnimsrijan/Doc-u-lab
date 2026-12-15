package com.doculab.document_service.enums;

/**
 * A caller's effective access to one document, lowest first. ADMIN is a platform admin who is
 * not the owner; admins can do everything an owner can.
 */
public enum AccessLevel {
    READER,
    EDITOR,
    OWNER,
    ADMIN;

    public boolean atLeast(AccessLevel required) {
        return compareTo(required) >= 0;
    }

    public static AccessLevel of(DocumentRole role) {
        return role == DocumentRole.EDITOR ? EDITOR : READER;
    }
}
