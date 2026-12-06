package com.codeeval.analyzer.model;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable result of one analysis. Built step by step with the {@link Builder}, which also
 * computes the weighted overall score and the grade, so a report can never be inconsistent.
 */
public final class EvaluationReport {

    private final String evaluationId;
    private final String repository;
    private final String suite;
    private final String language;
    private final List<CategoryResult> categories;
    private final List<String> notes;
    private final double overallScore;
    private final Grade grade;

    private EvaluationReport(Builder b, double overallScore) {
        this.evaluationId = b.evaluationId;
        this.repository = b.repository;
        this.suite = b.suite;
        this.language = b.language;
        this.categories = List.copyOf(b.categories);
        this.notes = List.copyOf(b.notes);
        this.overallScore = overallScore;
        this.grade = Grade.of(overallScore);
    }

    public static Builder builder() {
        return new Builder();
    }

    public EvaluationCompleted toEvent(Instant now) {
        return new EvaluationCompleted(EvaluationCompleted.idFor(evaluationId), evaluationId, repository, suite,
                language, overallScore, grade.name(), categories, notes, now);
    }

    public String evaluationId() { return evaluationId; }
    public String repository() { return repository; }
    public String suite() { return suite; }
    public String language() { return language; }
    public List<CategoryResult> categories() { return categories; }
    public List<String> notes() { return notes; }
    public double overallScore() { return overallScore; }
    public Grade grade() { return grade; }

    public static final class Builder {
        private String evaluationId;
        private String repository;
        private String suite = "Generic";
        private String language;
        private final List<CategoryResult> categories = new ArrayList<>();
        private final List<String> notes = new ArrayList<>();

        private Builder() {
        }

        public Builder evaluationId(String evaluationId) { this.evaluationId = evaluationId; return this; }
        public Builder repository(String repository) { this.repository = repository; return this; }
        public Builder suite(String suite) { this.suite = suite; return this; }
        public Builder language(String language) { this.language = language; return this; }
        public Builder category(CategoryResult category) { this.categories.add(category); return this; }
        public Builder note(String note) { this.notes.add(note); return this; }

        public EvaluationReport build() {
            Objects.requireNonNull(evaluationId, "evaluationId is required");
            Objects.requireNonNull(repository, "repository is required");
            if (categories.isEmpty()) {
                throw new IllegalStateException("A report needs at least one category");
            }
            double weightSum = categories.stream().mapToDouble(CategoryResult::weight).sum();
            double weighted = categories.stream().mapToDouble(c -> c.score() * c.weight()).sum();
            double overall = Math.round(weighted / weightSum * 10.0) / 10.0;
            return new EvaluationReport(this, overall);
        }
    }
}
