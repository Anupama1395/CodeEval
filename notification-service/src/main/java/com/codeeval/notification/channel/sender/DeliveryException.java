package com.codeeval.notification.channel.sender;

/** A delivery failed. {@code retryable} says whether trying again could help. */
public class DeliveryException extends RuntimeException {

    private final boolean retryable;

    public DeliveryException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
