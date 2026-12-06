package com.codeeval.events;

/** A message could not be converted to or from JSON. Retrying will not help. */
public class EventSerializationException extends RuntimeException {
    public EventSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
