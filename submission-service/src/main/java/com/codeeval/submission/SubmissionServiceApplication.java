package com.codeeval.submission;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Submission service: the public entry point. It owns the custom REST API and web UI, validates
 * requests, stores each evaluation's status and publishes EvaluationRequested events.
 */
@SpringBootApplication
public class SubmissionServiceApplication {

    public static final String CONFIG_NAME = "submission";

    public static void main(String[] args) {
        new SpringApplicationBuilder(SubmissionServiceApplication.class)
                .properties("spring.config.name=" + CONFIG_NAME)
                .run(args);
    }
}
