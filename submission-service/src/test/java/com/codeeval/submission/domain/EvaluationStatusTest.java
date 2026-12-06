package com.codeeval.submission.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.codeeval.submission.domain.EvaluationStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class EvaluationStatusTest {

    @Test
    void statusesOnlyMoveForward() {
        assertThat(PENDING.canMoveTo(QUEUED)).isTrue();
        assertThat(QUEUED.canMoveTo(ANALYZING)).isTrue();
        assertThat(ANALYZING.canMoveTo(COMPLETED)).isTrue();
        assertThat(ANALYZING.canMoveTo(QUEUED)).isFalse();
        assertThat(PENDING.canMoveTo(PENDING)).isFalse();
    }

    @Test
    void finalStatusesNeverChange() {
        assertThat(COMPLETED.canMoveTo(FAILED)).isFalse();
        assertThat(FAILED.canMoveTo(COMPLETED)).isFalse();
    }

    @Test
    void anyRunningEvaluationCanFail() {
        assertThat(PENDING.canMoveTo(FAILED)).isTrue();
        assertThat(QUEUED.canMoveTo(FAILED)).isTrue();
        assertThat(ANALYZING.canMoveTo(FAILED)).isTrue();
    }

    @Test
    void entityIgnoresALateEventAndRecordsCompletionTime() {
        Instant t0 = Instant.parse("2026-12-06T10:00:00Z");
        Evaluation e = Evaluation.pending("e1", "acme", "app", t0);

        assertThat(e.moveTo(COMPLETED, t0.plusSeconds(5))).isTrue();
        assertThat(e.moveTo(ANALYZING, t0.plusSeconds(6))).isFalse();

        assertThat(e.getStatus()).isEqualTo(COMPLETED);
        assertThat(e.getCompletedAt()).isEqualTo(t0.plusSeconds(5));
    }
}
