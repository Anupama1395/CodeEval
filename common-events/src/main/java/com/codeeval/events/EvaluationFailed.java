package com.codeeval.events;

import java.time.Instant;

/** An evaluation cannot finish. {@code stage} says which service gave up. */
public record EvaluationFailed(String eventId, String evaluationId, Stage stage, String reason,
                               Instant occurredAt) implements IntegrationEvent {

    public enum Stage { SUBMISSION, FETCH, ANALYSIS }

    public static EvaluationFailed of(String evaluationId, Stage stage, String reason, Instant now) {
        return new EvaluationFailed(IntegrationEvent.idFor(evaluationId, "failed-" + stage.name().toLowerCase()),
                evaluationId, stage, reason, now);
    }
}
