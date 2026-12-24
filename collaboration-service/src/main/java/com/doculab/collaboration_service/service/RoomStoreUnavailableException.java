package com.doculab.collaboration_service.service;

/** The co-editing store (Postgres) couldn't read or write; nothing was changed. */
public class RoomStoreUnavailableException extends RuntimeException {

    public RoomStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
