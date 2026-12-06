package com.codeeval.submission.application;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EventMapper;
import com.codeeval.submission.domain.Evaluation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** What the REST API returns for one evaluation (the entity itself is never exposed). */
public record EvaluationView(String id, String repository, String repositoryUrl, String status, String description,
                             String primaryLanguage, Integer stars, String suite, Double overallScore, String grade,
                             String failedStage, String failureReason, Long fetchMillis, Boolean fromCache,
                             Instant createdAt, Instant completedAt, Long durationMillis,
                             List<CategoryResult> categories, List<String> notes) {

    public static EvaluationView summary(Evaluation e) {
        return of(e, false);
    }

    public static EvaluationView detail(Evaluation e) {
        return of(e, true);
    }

    private static EvaluationView of(Evaluation e, boolean withReport) {
        List<CategoryResult> categories = List.of();
        List<String> notes = List.of();
        if (withReport && e.getReportJson() != null) {
            EvaluationCompleted report = EventMapper.INSTANCE.read(e.getReportJson(), EvaluationCompleted.class);
            categories = report.categories();
            notes = report.notes();
        }
        Instant end = e.getCompletedAt();
        return new EvaluationView(e.getId(), e.fullName(), "https://github.com/" + e.fullName(), e.getStatus().name(),
                e.getDescription(), e.getPrimaryLanguage(), e.getStars(), e.getSuite(), e.getOverallScore(), e.getGrade(),
                e.getFailedStage(), e.getFailureReason(), e.getFetchMillis(), e.getFromCache(), e.getCreatedAt(), end,
                end == null ? null : Duration.between(e.getCreatedAt(), end).toMillis(), categories, notes);
    }
}
