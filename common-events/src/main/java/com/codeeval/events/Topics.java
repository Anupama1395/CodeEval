package com.codeeval.events;

import java.util.List;

/** Kafka topic names: the only place they are written down. */
public final class Topics {

    /** submission-service → repo-fetcher-service */
    public static final String EVALUATION_REQUESTED = "codeeval.evaluation.requested";
    /** repo-fetcher-service → analyzer-service and submission-service */
    public static final String REPOSITORY_FETCHED = "codeeval.repository.fetched";
    /** analyzer-service → submission-service */
    public static final String EVALUATION_COMPLETED = "codeeval.evaluation.completed";
    /** repo-fetcher-service or analyzer-service → submission-service */
    public static final String EVALUATION_FAILED = "codeeval.evaluation.failed";

    /** Suffix of the dead-letter topic that receives messages that could not be processed. */
    public static final String DLT_SUFFIX = ".DLT";

    private Topics() {
    }

    public static List<String> all() {
        return List.of(EVALUATION_REQUESTED, REPOSITORY_FETCHED, EVALUATION_COMPLETED, EVALUATION_FAILED);
    }

    public static String deadLetter(String topic) {
        return topic + DLT_SUFFIX;
    }
}
