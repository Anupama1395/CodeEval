package com.codeeval.events;

import java.time.Instant;

/**
 * Common shape of every message on the bus. The evaluation id is the Kafka key, so all
 * messages about one evaluation go to the same partition and stay in order.
 */
public interface IntegrationEvent {

    /** Unique and deterministic: retries of the same step produce the same id. */
    String eventId();

    String evaluationId();

    Instant occurredAt();

    static String idFor(String evaluationId, String step) {
        return evaluationId + ":" + step;
    }
}
