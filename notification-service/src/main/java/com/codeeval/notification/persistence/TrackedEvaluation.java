package com.codeeval.notification.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * This service's own small copy of "which repository does evaluation X belong to", built from
 * EvaluationRequested events. EvaluationFailed carries only the id, and the notification service
 * must not read the submission service's database to look the name up.
 */
@Entity
@Table(name = "tracked_evaluations")
public class TrackedEvaluation {

    @Id
    private String evaluationId;
    private String repository;
    private Instant requestedAt;

    protected TrackedEvaluation() {
    }

    public TrackedEvaluation(String evaluationId, String repository, Instant requestedAt) {
        this.evaluationId = evaluationId;
        this.repository = repository;
        this.requestedAt = requestedAt;
    }

    public String getEvaluationId() { return evaluationId; }
    public String getRepository() { return repository; }
    public Instant getRequestedAt() { return requestedAt; }
}
