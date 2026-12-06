package com.codeeval.analyzer.model;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvaluationReportTest {

    @Test
    void overallScoreIsTheWeightedAverageAndDecidesTheGrade() {
        EvaluationReport report = EvaluationReport.builder().evaluationId("e1").repository("acme/app")
                .category(new CategoryResult("A", 100, 0.75, List.of(), List.of()))
                .category(new CategoryResult("B", 40, 0.25, List.of(), List.of()))
                .build();

        assertThat(report.overallScore()).isEqualTo(85.0);
        assertThat(report.grade()).isEqualTo(Grade.A);
    }

    @Test
    void cannotBuildAReportWithoutCategories() {
        assertThatThrownBy(() -> EvaluationReport.builder().evaluationId("e1").repository("acme/app").build())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void convertsToTheCompletedEvent() {
        EvaluationCompleted event = EvaluationReport.builder().evaluationId("e1").repository("acme/app").suite("Python")
                .category(new CategoryResult("A", 50, 1, List.of(), List.of())).note("n").build()
                .toEvent(Instant.EPOCH);

        assertThat(event.eventId()).isEqualTo("e1:completed");
        assertThat(event.grade()).isEqualTo("D");
        assertThat(event.notes()).containsExactly("n");
    }

    @Test
    void gradeBoundaries() {
        assertThat(Grade.of(84.9)).isEqualTo(Grade.B);
        assertThat(Grade.of(55)).isEqualTo(Grade.C);
        assertThat(Grade.of(39.9)).isEqualTo(Grade.F);
    }

    @Test
    void categoryWeightsAddUpToOne() {
        double sum = 0;
        for (Category c : Category.values()) sum += c.weight();
        assertThat(sum).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
    }
}
