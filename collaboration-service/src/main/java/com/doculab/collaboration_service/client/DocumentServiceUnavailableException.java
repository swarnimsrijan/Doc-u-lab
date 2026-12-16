package com.doculab.collaboration_service.client;

/** document-service didn't give a usable answer; callers fail closed. */
public class DocumentServiceUnavailableException extends RuntimeException {

    public DocumentServiceUnavailableException(String reason) {
        super(reason);
    }
}
