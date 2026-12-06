package com.codeeval.submission.application;

import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EventMapper;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.submission.domain.Evaluation;
import com.codeeval.submission.domain.EvaluationRepository;
import com.codeeval.submission.domain.EvaluationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Applies status changes to the evaluations table. Every change goes through
 * {@link Evaluation#moveTo}, so late or duplicate events cannot move an evaluation backwards.
 */
@Service
public class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);
    private final EvaluationRepository evaluations;
    private final Clock clock;

    public EvaluationService(EvaluationRepository evaluations, Clock clock) {
        this.evaluations = evaluations;
        this.clock = clock;
    }

    @Transactional
    public Evaluation create(String owner, String repository) {
        return evaluations.save(Evaluation.pending(UUID.randomUUID().toString(), owner, repository, clock.instant()));
    }

    @Transactional
    public void markQueued(String id) {
        find(id).ifPresent(e -> e.moveTo(EvaluationStatus.QUEUED, clock.instant()));
    }

    @Transactional
    public void markAnalyzing(RepositoryFetched event) {
        find(event.evaluationId()).ifPresent(e -> {
            var s = event.snapshot();
            e.recordRepositoryDetails(s.description(), s.primaryLanguage(), s.stars(), event.fetchMillis(), event.fromCache());
            e.moveTo(EvaluationStatus.ANALYZING, clock.instant());
        });
    }

    @Transactional
    public void complete(EvaluationCompleted event) {
        find(event.evaluationId()).ifPresent(e -> {
            if (e.moveTo(EvaluationStatus.COMPLETED, clock.instant())) {
                e.recordResult(event.suite(), event.overallScore(), event.grade(), EventMapper.INSTANCE.write(event));
            }
        });
    }

    @Transactional
    public void fail(String id, EvaluationFailed.Stage stage, String reason) {
        find(id).ifPresent(e -> {
            if (e.moveTo(EvaluationStatus.FAILED, clock.instant())) {
                e.recordFailure(stage.name(), reason);
            }
        });
    }

    private Optional<Evaluation> find(String id) {
        Optional<Evaluation> evaluation = evaluations.findById(id);
        if (evaluation.isEmpty()) {
            log.warn("Event for unknown evaluation {} ignored", id);
        }
        return evaluation;
    }
}
