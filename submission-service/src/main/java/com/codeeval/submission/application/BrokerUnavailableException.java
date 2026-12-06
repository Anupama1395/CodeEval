package com.codeeval.submission.application;

/** The evaluation was saved but could not be queued because Kafka did not accept the message. */
public class BrokerUnavailableException extends RuntimeException {
    public BrokerUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
