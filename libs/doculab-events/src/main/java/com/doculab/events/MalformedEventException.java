package com.doculab.events;

/** A message that can never be processed (bad JSON, missing fields). Consumers send it to the DLT. */
public class MalformedEventException extends RuntimeException {

    public MalformedEventException(String message) {
        super(message);
    }

    public MalformedEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
