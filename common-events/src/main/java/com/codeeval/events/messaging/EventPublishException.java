package com.codeeval.events.messaging;

/** Kafka did not accept a message in time (for example, the broker is down). */
public class EventPublishException extends RuntimeException {
    public EventPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
