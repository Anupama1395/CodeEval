package com.codeeval.fetcher.messaging;

import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.RepositorySnapshot;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.events.messaging.EventPublisher;
import com.codeeval.fetcher.command.FetchRepositoryCommand;
import com.codeeval.fetcher.command.RetryingCommandExecutor;
import com.codeeval.fetcher.github.GitHubUnavailableException;
import com.codeeval.fetcher.github.RepositoryNotFoundException;
import com.codeeval.fetcher.source.RepositoryCoordinates;
import com.codeeval.fetcher.source.RepositorySource;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** Consumes EvaluationRequested; publishes RepositoryFetched, or EvaluationFailed if GitHub cannot help. */
@Component
public class EvaluationRequestedConsumer extends AbstractEventConsumer<EvaluationRequested> {

    private final RepositorySource repositories;
    private final RetryingCommandExecutor executor;
    private final EventPublisher publisher;
    private final Clock clock;

    public EvaluationRequestedConsumer(ProcessedEventStore processed, RepositorySource repositories,
                                       RetryingCommandExecutor executor, EventPublisher publisher, Clock clock) {
        super(EvaluationRequested.class, processed);
        this.repositories = repositories;
        this.executor = executor;
        this.publisher = publisher;
        this.clock = clock;
    }

    @KafkaListener(topics = Topics.EVALUATION_REQUESTED, groupId = "repo-fetcher-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationRequested request) {
        RepositoryCoordinates repository = new RepositoryCoordinates(request.owner(), request.repository());
        boolean fromCache = repositories.isCached(repository);
        long start = System.nanoTime();
        try {
            RepositorySnapshot snapshot = executor.execute(new FetchRepositoryCommand(repositories, repository));
            long millis = (System.nanoTime() - start) / 1_000_000;
            publisher.publish(Topics.REPOSITORY_FETCHED,
                    RepositoryFetched.of(request.evaluationId(), snapshot, millis, fromCache, clock.instant()));
        } catch (RepositoryNotFoundException | GitHubUnavailableException e) {
            log.warn("Evaluation {} cannot be fetched: {}", request.evaluationId(), e.getMessage());
            publisher.publish(Topics.EVALUATION_FAILED,
                    EvaluationFailed.of(request.evaluationId(), EvaluationFailed.Stage.FETCH, e.getMessage(), clock.instant()));
        }
    }
}
