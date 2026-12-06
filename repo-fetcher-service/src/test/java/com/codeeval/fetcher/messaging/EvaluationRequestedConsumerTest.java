package com.codeeval.fetcher.messaging;

import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.EventMapper;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.Topics;
import com.codeeval.fetcher.command.RetryingCommandExecutor;
import com.codeeval.fetcher.github.RepositoryNotFoundException;
import com.codeeval.fetcher.source.RepositorySource;
import com.codeeval.fetcher.support.InMemoryProcessedEventStore;
import com.codeeval.fetcher.support.RecordingPublisher;
import com.codeeval.fetcher.support.Snapshots;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluationRequestedConsumerTest {

    private final RecordingPublisher publisher = new RecordingPublisher();
    private final AtomicInteger fetches = new AtomicInteger();
    private final RepositorySource source = repo -> {
        fetches.incrementAndGet();
        if (repo.name().equals("missing")) throw new RepositoryNotFoundException(repo.fullName());
        return Snapshots.of(repo.owner(), repo.name());
    };
    private final EvaluationRequestedConsumer consumer = new EvaluationRequestedConsumer(new InMemoryProcessedEventStore(),
            source, new RetryingCommandExecutor(1, Duration.ZERO, d -> { }), publisher, Clock.systemUTC());

    private String request(String id, String repo) {
        return EventMapper.INSTANCE.write(EvaluationRequested.of(id, "acme", repo, Instant.now()));
    }

    @Test
    void publishesTheFetchedRepository() {
        consumer.onMessage(request("e1", "shop"));

        assertThat(publisher.sent).singleElement().satisfies(s -> {
            assertThat(s.topic()).isEqualTo(Topics.REPOSITORY_FETCHED);
            assertThat(((RepositoryFetched) s.event()).snapshot().fullName()).isEqualTo("acme/shop");
        });
    }

    @Test
    void publishesAFailureWhenTheRepositoryDoesNotExist() {
        consumer.onMessage(request("e2", "missing"));

        assertThat(publisher.sent).singleElement().satisfies(s -> {
            assertThat(s.topic()).isEqualTo(Topics.EVALUATION_FAILED);
            EvaluationFailed failed = (EvaluationFailed) s.event();
            assertThat(failed.stage()).isEqualTo(EvaluationFailed.Stage.FETCH);
            assertThat(failed.reason()).contains("not found");
        });
    }

    @Test
    void aRedeliveredRequestDoesNotCallGitHubAgain() {
        consumer.onMessage(request("e3", "shop"));
        consumer.onMessage(request("e3", "shop"));

        assertThat(fetches).hasValue(1);
        assertThat(publisher.sent).hasSize(1);
    }
}
