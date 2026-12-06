package com.codeeval.events;

import java.time.Instant;

/** A user asked for a repository to be evaluated. */
public record EvaluationRequested(String eventId, String evaluationId, String owner, String repository,
                                  Instant occurredAt) implements IntegrationEvent {

    public static EvaluationRequested of(String evaluationId, String owner, String repository, Instant now) {
        return new EvaluationRequested(IntegrationEvent.idFor(evaluationId, "requested"), evaluationId, owner, repository, now);
    }
}
