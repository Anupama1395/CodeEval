package com.codeeval.submission.application;

import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.Topics;
import com.codeeval.events.messaging.EventPublishException;
import com.codeeval.events.messaging.EventPublisher;
import com.codeeval.submission.domain.Evaluation;
import com.codeeval.submission.domain.EvaluationRepository;
import com.codeeval.submission.domain.EvaluationStatus;
import com.codeeval.submission.validation.RepositoryUrlValidator;
import com.codeeval.submission.validation.ValidationContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Facade: the one class the REST controller talks to. It hides the validation chain, the
 * repository, the status service and Kafka behind use-case methods.
 */
@Component
public class EvaluationFacade {

    public record SubmitResult(EvaluationView evaluation, boolean created) {
    }

    public record Stats(Map<EvaluationStatus, Long> byStatus, Double averageScore) {
    }

    private static final Logger log = LoggerFactory.getLogger(EvaluationFacade.class);
    private static final Set<EvaluationStatus> IN_FLIGHT = Set.of(EvaluationStatus.PENDING, EvaluationStatus.QUEUED,
            EvaluationStatus.ANALYZING);

    private final RepositoryUrlValidator validator;
    private final EvaluationRepository evaluations;
    private final EvaluationService service;
    private final EventPublisher publisher;
    private final Clock clock;
    private final PipelineActivity activity;

    public EvaluationFacade(RepositoryUrlValidator validator, EvaluationRepository evaluations, EvaluationService service,
                            EventPublisher publisher, Clock clock, PipelineActivity activity) {
        this.validator = validator;
        this.evaluations = evaluations;
        this.service = service;
        this.publisher = publisher;
        this.clock = clock;
        this.activity = activity;
    }

    /**
     * Validates the URL, saves the evaluation and queues it. If the same repository is already
     * being evaluated, returns that evaluation instead of starting a second one.
     */
    public SubmitResult submit(String repositoryUrl) {
        ValidationContext url = validator.validate(repositoryUrl);
        var running = evaluations.findFirstByOwnerIgnoreCaseAndRepositoryIgnoreCaseAndStatusIn(
                url.owner(), url.repository(), IN_FLIGHT);
        if (running.isPresent()) {
            return new SubmitResult(EvaluationView.summary(running.get()), false);
        }

        Evaluation evaluation = service.create(url.owner(), url.repository());   // committed before publishing
        EvaluationRequested requested = EvaluationRequested.of(evaluation.getId(), url.owner(), url.repository(), clock.instant());
        try {
            publisher.publish(Topics.EVALUATION_REQUESTED, requested);
        } catch (EventPublishException e) {
            service.fail(evaluation.getId(), EvaluationFailed.Stage.SUBMISSION, "Message broker unavailable");
            throw new BrokerUnavailableException("The evaluation could not be queued; please try again", e);
        }
        service.markQueued(evaluation.getId());
        try {
            activity.published(requested);
        } catch (RuntimeException e) {          // the feed is a view: never fail a submission because of it
            log.warn("Could not record EvaluationRequested for {} in the pipeline feed", evaluation.getId(), e);
        }
        return new SubmitResult(get(evaluation.getId()), true);
    }

    public EvaluationView get(String id) {
        return evaluations.findById(id).map(EvaluationView::detail).orElseThrow(() -> new EvaluationNotFoundException(id));
    }

    public List<EvaluationView> recent(EvaluationStatus status) {
        List<Evaluation> rows = status == null
                ? evaluations.findTop50ByOrderByCreatedAtDesc()
                : evaluations.findTop50ByStatusOrderByCreatedAtDesc(status);
        return rows.stream().map(EvaluationView::summary).toList();
    }

    /** Best score per repository, highest first. */
    public List<EvaluationView> leaderboard(int size) {
        Map<String, Evaluation> best = new LinkedHashMap<>();
        for (Evaluation e : evaluations.findTop100ByStatusOrderByOverallScoreDescCompletedAtDesc(EvaluationStatus.COMPLETED)) {
            best.putIfAbsent(e.fullName().toLowerCase(), e);
        }
        return best.values().stream().limit(size).map(EvaluationView::summary).toList();
    }

    /** Portfolio-wide insights over the most recent completed evaluations (Insights page). */
    public InsightsCalculator.Insights insights() {
        List<InsightsCalculator.Sample> samples = evaluations
                .findTop500ByStatusOrderByCompletedAtDesc(EvaluationStatus.COMPLETED).stream()
                .filter(e -> e.getOverallScore() != null)
                .map(e -> new InsightsCalculator.Sample(e.getId(), e.fullName(), e.getPrimaryLanguage(),
                        e.getOverallScore(), e.getGrade(), e.getCompletedAt(), EvaluationView.detail(e).categories()))
                .toList();
        return InsightsCalculator.calculate(samples);
    }

    public PipelineActivity.Summary activity(int limit, Long afterId) {
        return activity.recent(limit, afterId);
    }

    /** One evaluation's Kafka messages, oldest first. Unknown ids give 404 like {@link #get}. */
    public List<PipelineActivity.Entry> trace(String id) {
        if (!evaluations.existsById(id)) throw new EvaluationNotFoundException(id);
        return activity.trace(id);
    }

    public Stats stats() {
        Map<EvaluationStatus, Long> counts = new EnumMap<>(EvaluationStatus.class);
        for (EvaluationStatus s : EvaluationStatus.values()) counts.put(s, 0L);
        for (Object[] row : evaluations.countByStatus()) counts.put((EvaluationStatus) row[0], (Long) row[1]);
        Double avg = evaluations.averageScore();
        return new Stats(counts, avg == null ? null : Math.round(avg * 10) / 10.0);
    }
}
