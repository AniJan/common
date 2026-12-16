package com.devicemon.common.kafka;

/** Poison message: retrying cannot help, so it goes straight to the dead-letter topic. */
public class EventDeserializationException extends RuntimeException {
    public EventDeserializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
