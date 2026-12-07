package com.codeeval.notification.application;

public class SubscriptionNotFoundException extends RuntimeException {

    public SubscriptionNotFoundException(Long id) {
        super("No subscription with id " + id);
    }
}
