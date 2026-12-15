package com.doculab.document_service.exceptions;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** Factory for the service's API errors, so codes and messages stay in one place. */
public final class Errors {

    private Errors() {}

    /** Also used when the caller has no access at all, so existence isn't revealed. */
    public static ApiException documentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document not found.");
    }

    public static ApiException insufficientRole(String required) {
        return new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE",
                "This action needs " + required + " access to the document.");
    }

    public static ApiException versionNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "VERSION_NOT_FOUND", "Version not found.");
    }

    public static ApiException nothingToPublish(int latestVersion) {
        return new ApiException(HttpStatus.CONFLICT, "NOTHING_TO_PUBLISH",
                "Content and title are unchanged since version " + latestVersion + ".",
                Map.of("latestVersion", latestVersion));
    }

    public static ApiException cannotShareWithOwner() {
        return new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_SHARE_WITH_OWNER",
                "The owner already has full access and can't be given a share.");
    }

    public static ApiException shareNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "SHARE_NOT_FOUND", "That user has no share on this document.");
    }

    public static ApiException editConflict(long currentRevision) {
        return new ApiException(HttpStatus.CONFLICT, "EDIT_CONFLICT",
                "The document changed since you loaded it. Reload, merge and retry.",
                Map.of("currentRevision", currentRevision));
    }

    public static ApiException invalidContent(String type, String reason) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CONTENT",
                "Content is not valid " + type + ": " + reason);
    }

    public static ApiException contentTooLarge(int maxBytes) {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "CONTENT_TOO_LARGE",
                "Content exceeds " + maxBytes + " bytes.");
    }
}
