package com.codeeval.submission.validation;

import java.util.List;

public class InvalidRepositoryUrlException extends RuntimeException {

    private final List<String> errors;

    public InvalidRepositoryUrlException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
