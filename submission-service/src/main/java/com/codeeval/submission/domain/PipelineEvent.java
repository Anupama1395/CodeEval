package com.codeeval.submission.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One Kafka message as the submission service saw it: published (EvaluationRequested) or
 * received (RepositoryFetched, EvaluationCompleted, EvaluationFailed). The live pipeline feed
 * and each report's message trace are read from this table.
 * <p>
 * The type is kept as text, not a database enum, so adding an event type later needs no schema change.
 */
@Entity
@Table(name = "pipeline_events", indexes = @Index(name = "idx_pipeline_eval", columnList = "evaluationId"))
public class PipelineEvent {

    public enum Type { REQUESTED, FETCHED, COMPLETED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 20, nullable = false)
    private String type;
    @Column(length = 80, nullable = false)
    private String topic;
    @Column(length = 40, nullable = false)
    private String fromService;
    @Column(length = 36, nullable = false)
    private String evaluationId;
    @Column(length = 200)
    private String repository;
    @Column(length = 500)
    private String detail;
    /** When the sending service created the event. */
    private Instant occurredAt;
    /** When the submission service published or processed it. */
    private Instant recordedAt;

    protected PipelineEvent() {
    }

    public PipelineEvent(Type type, String topic, String fromService, String evaluationId, String repository,
                         String detail, Instant occurredAt, Instant recordedAt) {
        this.type = type.name();
        this.topic = topic;
        this.fromService = fromService;
        this.evaluationId = evaluationId;
        this.repository = repository;
        this.detail = detail == null || detail.length() <= 500 ? detail : detail.substring(0, 497) + "...";
        this.occurredAt = occurredAt;
        this.recordedAt = recordedAt;
    }

    public Long getId() { return id; }
    public Type getType() { return Type.valueOf(type); }
    public String getTopic() { return topic; }
    public String getFromService() { return fromService; }
    public String getEvaluationId() { return evaluationId; }
    public String getRepository() { return repository; }
    public String getDetail() { return detail; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getRecordedAt() { return recordedAt; }
}
