package com.codeeval.submission.validation;

import java.util.ArrayList;
import java.util.List;

/** Travels along the validation chain: the raw input, what was parsed so far, and any errors. */
public class ValidationContext {

    private final String input;
    private String owner;
    private String repository;
    private final List<String> errors = new ArrayList<>();

    public ValidationContext(String input) {
        this.input = input == null ? "" : input.trim();
    }

    public String input() { return input; }
    public String owner() { return owner; }
    public String repository() { return repository; }
    public List<String> errors() { return List.copyOf(errors); }
    public boolean isValid() { return errors.isEmpty(); }

    void parsed(String owner, String repository) {
        this.owner = owner;
        this.repository = repository;
    }

    void reject(String error) {
        errors.add(error);
    }
}
