package com.codeeval.submission.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * One evaluation request and its current status: the submission service's read model.
 * {@code @Version} enables optimistic locking: if two consumers update the same row at once, one
 * fails and Kafka redelivers its message, which then sees the latest state.
 */
@Entity
@Table(name = "evaluations", indexes = @Index(name = "idx_eval_repo", columnList = "owner,repository"))
public class Evaluation {

    @Id
    private String id;
    @Version
    private long version;
    private String owner;
    private String repository;
    @Enumerated(EnumType.STRING)
    private EvaluationStatus status;
    @Column(length = 1000)
    private String description;
    private String primaryLanguage;
    private Integer stars;
    private Long fetchMillis;
    private Boolean fromCache;
    private String suite;
    private Double overallScore;
    private String grade;
    @Lob
    @Column(columnDefinition = "CLOB")
    private String reportJson;
    @Column(length = 1000)
    private String failureReason;
    private String failedStage;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant completedAt;

    protected Evaluation() {
    }

    public static Evaluation pending(String id, String owner, String repository, Instant now) {
        Evaluation e = new Evaluation();
        e.id = id;
        e.owner = owner;
        e.repository = repository;
        e.status = EvaluationStatus.PENDING;
        e.createdAt = now;
        e.updatedAt = now;
        return e;
    }

    /** Moves to {@code next} if allowed; returns false (and changes nothing) otherwise. */
    public boolean moveTo(EvaluationStatus next, Instant now) {
        if (!status.canMoveTo(next)) {
            return false;
        }
        status = next;
        updatedAt = now;
        if (next.isTerminal()) {
            completedAt = now;
        }
        return true;
    }

    public void recordRepositoryDetails(String description, String primaryLanguage, int stars, long fetchMillis, boolean fromCache) {
        this.description = description;
        this.primaryLanguage = primaryLanguage;
        this.stars = stars;
        this.fetchMillis = fetchMillis;
        this.fromCache = fromCache;
    }

    public void recordResult(String suite, double overallScore, String grade, String reportJson) {
        this.suite = suite;
        this.overallScore = overallScore;
        this.grade = grade;
        this.reportJson = reportJson;
    }

    public void recordFailure(String stage, String reason) {
        this.failedStage = stage;
        this.failureReason = reason;
    }

    public String fullName() {
        return owner + "/" + repository;
    }

    public String getId() { return id; }
    public long getVersion() { return version; }
    public String getOwner() { return owner; }
    public String getRepository() { return repository; }
    public EvaluationStatus getStatus() { return status; }
    public String getDescription() { return description; }
    public String getPrimaryLanguage() { return primaryLanguage; }
    public Integer getStars() { return stars; }
    public Long getFetchMillis() { return fetchMillis; }
    public Boolean getFromCache() { return fromCache; }
    public String getSuite() { return suite; }
    public Double getOverallScore() { return overallScore; }
    public String getGrade() { return grade; }
    public String getReportJson() { return reportJson; }
    public String getFailureReason() { return failureReason; }
    public String getFailedStage() { return failedStage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
