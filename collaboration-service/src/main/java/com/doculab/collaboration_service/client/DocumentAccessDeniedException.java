package com.doculab.collaboration_service.client;

/** The caller can't see the document (or their token was refused). */
public class DocumentAccessDeniedException extends RuntimeException {

    public DocumentAccessDeniedException() {
        super("no access to document");
    }
}
