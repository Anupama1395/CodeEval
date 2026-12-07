package com.codeeval.notification.application;

import java.util.List;

public class InvalidSubscriptionException extends RuntimeException {

    private final List<String> errors;

    public InvalidSubscriptionException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
