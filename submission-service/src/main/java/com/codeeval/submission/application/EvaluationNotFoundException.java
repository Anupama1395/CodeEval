package com.codeeval.submission.application;

public class EvaluationNotFoundException extends RuntimeException {
    public EvaluationNotFoundException(String id) {
        super("No evaluation with id " + id);
    }
}
