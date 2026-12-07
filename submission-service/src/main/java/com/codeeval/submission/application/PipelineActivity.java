package com.codeeval.submission.application;

import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.Topics;
import com.codeeval.submission.domain.Evaluation;
import com.codeeval.submission.domain.EvaluationRepository;
import com.codeeval.submission.domain.PipelineEvent;
import com.codeeval.submission.domain.PipelineEventRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The live pipeline feed: every Kafka message the submission service publishes or processes.
 * <p>
 * The Kafka listeners call this from inside their own transaction, so the feed row is committed
 * together with the status change and the processed-event marker. A redelivered message is
 * skipped by the idempotent consumer before it gets here, so each event appears exactly once.
 */
@Service
public class PipelineActivity {

    public static final int MAX_LIMIT = 200;

    /** One feed row as the REST API returns it. {@code transitMillis}: time from creation to processing. */
    public record Entry(Long id, String type, String topic, String from, List<String> to, String evaluationId,
                        String repository, String detail, Instant occurredAt, Instant recordedAt, Long transitMillis) {

        static Entry of(PipelineEvent e) {
            Long transit = e.getType() == PipelineEvent.Type.REQUESTED || e.getOccurredAt() == null ? null
                    : Math.max(0, Duration.between(e.getOccurredAt(), e.getRecordedAt()).toMillis());
            return new Entry(e.getId(), e.getType().name(), e.getTopic(), e.getFromService(), receivers(e.getType()),
                    e.getEvaluationId(), e.getRepository(), e.getDetail(), e.getOccurredAt(), e.getRecordedAt(), transit);
        }
    }

    public record Summary(Map<String, Long> counts, List<Entry> events) {
    }

    private final PipelineEventRepository events;
    private final EvaluationRepository evaluations;
    private final Clock clock;

    public PipelineActivity(PipelineEventRepository events, EvaluationRepository evaluations, Clock clock) {
        this.events = events;
        this.evaluations = evaluations;
        this.clock = clock;
    }

    // ---------- recording ----------

    @Transactional
    public void published(EvaluationRequested e) {
        save(PipelineEvent.Type.REQUESTED, Topics.EVALUATION_REQUESTED, "submission-service", e.evaluationId(),
                e.owner() + "/" + e.repository(), "Queued for the repo fetcher", e.occurredAt());
    }

    @Transactional
    public void received(RepositoryFetched e) {
        var s = e.snapshot();
        String detail = "%s · %,d files · %,d stars · GitHub %s".formatted(
                s.primaryLanguage() == null ? "No main language" : s.primaryLanguage(), s.paths().size(), s.stars(),
                e.fromCache() ? "cache" : e.fetchMillis() + " ms");
        save(PipelineEvent.Type.FETCHED, Topics.REPOSITORY_FETCHED, "repo-fetcher-service", e.evaluationId(),
                s.fullName(), detail, e.occurredAt());
    }

    @Transactional
    public void received(EvaluationCompleted e) {
        save(PipelineEvent.Type.COMPLETED, Topics.EVALUATION_COMPLETED, "analyzer-service", e.evaluationId(),
                e.fullName(), "Grade %s · %.1f/100 · %s rules".formatted(e.grade(), e.overallScore(), e.suite()),
                e.occurredAt());
    }

    @Transactional
    public void received(EvaluationFailed e) {
        String from = switch (e.stage()) {
            case FETCH -> "repo-fetcher-service";
            case ANALYSIS -> "analyzer-service";
            case SUBMISSION -> "submission-service";
        };
        String repository = evaluations.findById(e.evaluationId()).map(Evaluation::fullName).orElse(null);
        save(PipelineEvent.Type.FAILED, Topics.EVALUATION_FAILED, from, e.evaluationId(), repository,
                e.stage() + ": " + e.reason(), e.occurredAt());
    }

    private void save(PipelineEvent.Type type, String topic, String from, String evaluationId, String repository,
                      String detail, Instant occurredAt) {
        events.save(new PipelineEvent(type, topic, from, evaluationId, repository, detail, occurredAt, clock.instant()));
    }

    // ---------- reading ----------

    /** Newest first. With {@code afterId}, only events newer than that one (for polling). */
    @Transactional(readOnly = true)
    public Summary recent(int limit, Long afterId) {
        Limit max = Limit.of(Math.clamp(limit, 1, MAX_LIMIT));
        List<PipelineEvent> rows = afterId == null ? events.findByOrderByIdDesc(max)
                : events.findByIdGreaterThanOrderByIdDesc(afterId, max);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (PipelineEvent.Type t : PipelineEvent.Type.values()) counts.put(t.name(), 0L);
        for (Object[] row : events.countByType()) counts.put((String) row[0], (Long) row[1]);
        return new Summary(counts, rows.stream().map(Entry::of).toList());
    }

    /** One evaluation's messages, oldest first: the report page's message trace. */
    @Transactional(readOnly = true)
    public List<Entry> trace(String evaluationId) {
        return events.findByEvaluationIdOrderByIdAsc(evaluationId).stream().map(Entry::of).toList();
    }

    /** Which services consume each topic (who else got the message besides this service). */
    static List<String> receivers(PipelineEvent.Type type) {
        return switch (type) {
            case REQUESTED -> List.of("repo-fetcher-service", "notification-service");
            case FETCHED -> List.of("analyzer-service", "submission-service");
            case COMPLETED, FAILED -> List.of("submission-service", "notification-service");
        };
    }
}
