package com.codeeval.analyzer;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Analyzer service: turns a RepositoryFetched event into a scored report (EvaluationCompleted).
 * It never calls GitHub; everything it needs is inside the event.
 */
@SpringBootApplication
public class AnalyzerApplication {

    public static final String CONFIG_NAME = "analyzer";

    public static void main(String[] args) {
        new SpringApplicationBuilder(AnalyzerApplication.class)
                .properties("spring.config.name=" + CONFIG_NAME)
                .run(args);
    }
}
