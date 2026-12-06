package com.codeeval.submission.domain;

/**
 * Lifecycle of an evaluation. Events come from different topics and may arrive out of order, so
 * a status may only move forward, and COMPLETED/FAILED are final.
 */
public enum EvaluationStatus {
    PENDING(0), QUEUED(1), ANALYZING(2), COMPLETED(3), FAILED(3);

    private final int rank;

    EvaluationStatus(int rank) {
        this.rank = rank;
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED;
    }

    public boolean canMoveTo(EvaluationStatus next) {
        return !isTerminal() && next.rank > rank;
    }
}
