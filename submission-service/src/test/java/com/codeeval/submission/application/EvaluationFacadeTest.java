package com.codeeval.submission.application;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.IntegrationEvent;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.RepositorySnapshot;
import com.codeeval.events.Topics;
import com.codeeval.events.messaging.EventPublishException;
import com.codeeval.events.messaging.EventPublisher;
import com.codeeval.submission.domain.EvaluationRepository;
import com.codeeval.submission.domain.EvaluationStatus;
import com.codeeval.submission.validation.InvalidRepositoryUrlException;
import com.codeeval.submission.validation.RepositoryUrlValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Facade + status service against a real (in-memory) database; Kafka is replaced by a recorder. */
@DataJpaTest
@Import({EvaluationService.class, PipelineActivity.class, EvaluationFacadeTest.Config.class})
class EvaluationFacadeTest {

    @TestConfiguration
    static class Config {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    EvaluationRepository repository;
    @Autowired
    EvaluationService service;
    @Autowired
    PipelineActivity activity;

    private final List<IntegrationEvent> published = new ArrayList<>();
    private boolean brokerDown;
    private EvaluationFacade facade;

    @BeforeEach
    void setUp() {
        EventPublisher publisher = (topic, event) -> {
            if (brokerDown) throw new EventPublishException("down", null);
            assertThat(topic).isEqualTo(Topics.EVALUATION_REQUESTED);
            published.add(event);
        };
        facade = new EvaluationFacade(new RepositoryUrlValidator(), repository, service, publisher, Clock.systemUTC(), activity);
    }

    @Test
    void submittingSavesTheEvaluationAndPublishesARequest() {
        var result = facade.submit("https://github.com/acme/app");

        assertThat(result.created()).isTrue();
        assertThat(result.evaluation().status()).isEqualTo("QUEUED");
        assertThat(published).singleElement().isInstanceOfSatisfying(EvaluationRequested.class, e -> {
            assertThat(e.evaluationId()).isEqualTo(result.evaluation().id());
            assertThat(e.owner()).isEqualTo("acme");
            assertThat(e.repository()).isEqualTo("app");
        });
    }

    @Test
    void theSameRepositoryIsNotQueuedTwiceWhileRunning() {
        var first = facade.submit("acme/app");
        var second = facade.submit("https://github.com/ACME/App");

        assertThat(second.created()).isFalse();
        assertThat(second.evaluation().id()).isEqualTo(first.evaluation().id());
        assertThat(published).hasSize(1);
    }

    @Test
    void invalidUrlsAreRejectedBeforeAnythingIsSaved() {
        assertThatThrownBy(() -> facade.submit("https://example.com/x/y")).isInstanceOf(InvalidRepositoryUrlException.class);
        assertThat(repository.count()).isZero();
    }

    @Test
    void whenKafkaIsDownTheEvaluationIsMarkedFailed() {
        brokerDown = true;

        assertThatThrownBy(() -> facade.submit("acme/app")).isInstanceOf(BrokerUnavailableException.class);

        var saved = repository.findAll().getFirst();
        assertThat(saved.getStatus()).isEqualTo(EvaluationStatus.FAILED);
        assertThat(saved.getFailedStage()).isEqualTo("SUBMISSION");
    }

    @Test
    void eventsMoveTheEvaluationThroughItsLifecycleAndLateEventsAreIgnored() {
        String id = facade.submit("acme/app").evaluation().id();
        Instant now = Instant.now();
        RepositorySnapshot snapshot = new RepositorySnapshot("acme", "app", "acme/app", "Demo app", "", "main", "Java",
                Map.of(), 7, 0, 0, null, List.of(), false, now, now, List.of(), false, "", List.of());
        EvaluationCompleted completed = new EvaluationCompleted(EvaluationCompleted.idFor(id), id, "acme/app", "JVM (Java/Kotlin)",
                "Java", 77.5, "B", List.of(new CategoryResult("Testing", 80, 0.25, List.of("tests"), List.of())), List.of(), now);

        service.markAnalyzing(RepositoryFetched.of(id, snapshot, 300, false, now));
        assertThat(facade.get(id).status()).isEqualTo("ANALYZING");

        service.complete(completed);
        service.fail(id, EvaluationFailed.Stage.FETCH, "late failure");         // arrives after completion
        service.markAnalyzing(RepositoryFetched.of(id, snapshot, 300, false, now)); // duplicate, out of order

        EvaluationView view = facade.get(id);
        assertThat(view.status()).isEqualTo("COMPLETED");
        assertThat(view.grade()).isEqualTo("B");
        assertThat(view.stars()).isEqualTo(7);
        assertThat(view.failureReason()).isNull();
        assertThat(view.categories()).singleElement().extracting(CategoryResult::score).isEqualTo(80);
        assertThat(facade.leaderboard(10)).extracting(EvaluationView::repository).containsExactly("acme/app");
        assertThat(facade.stats().byStatus()).containsEntry(EvaluationStatus.COMPLETED, 1L);
    }

    @Test
    void thePipelineFeedRecordsEveryMessageNewestFirstAndEachReportGetsItsTrace() {
        String id = facade.submit("acme/app").evaluation().id();
        Instant sentAt = Instant.now().minusMillis(250);
        RepositorySnapshot snapshot = new RepositorySnapshot("acme", "app", "acme/app", "Demo", "", "main", "Java",
                Map.of(), 1200, 0, 0, null, List.of(), false, sentAt, sentAt, List.of("pom.xml", "src/A.java"), false, "", List.of());
        activity.received(RepositoryFetched.of(id, snapshot, 300, false, sentAt));
        activity.received(new EvaluationCompleted(EvaluationCompleted.idFor(id), id, "acme/app", "JVM (Java/Kotlin)",
                "Java", 77.5, "B", List.of(), List.of(), Instant.now()));

        PipelineActivity.Summary feed = facade.activity(50, null);
        assertThat(feed.events()).extracting(PipelineActivity.Entry::type).containsExactly("COMPLETED", "FETCHED", "REQUESTED");
        assertThat(feed.counts()).containsEntry("REQUESTED", 1L).containsEntry("FETCHED", 1L)
                .containsEntry("COMPLETED", 1L).containsEntry("FAILED", 0L);

        PipelineActivity.Entry fetched = feed.events().get(1);
        assertThat(fetched.from()).isEqualTo("repo-fetcher-service");
        assertThat(fetched.to()).containsExactly("analyzer-service", "submission-service");
        assertThat(fetched.detail()).isEqualTo("Java · 2 files · 1,200 stars · GitHub 300 ms");
        assertThat(fetched.transitMillis()).isGreaterThanOrEqualTo(250);
        assertThat(feed.events().get(2).transitMillis()).as("published here, so no transit time").isNull();
        assertThat(feed.events().get(0).detail()).isEqualTo("Grade B · 77.5/100 · JVM (Java/Kotlin) rules");

        Long requestedId = feed.events().get(2).id();
        assertThat(facade.activity(50, requestedId).events()).as("polling returns only newer events").hasSize(2);
        assertThat(facade.trace(id)).extracting(PipelineActivity.Entry::type).containsExactly("REQUESTED", "FETCHED", "COMPLETED");
        assertThatThrownBy(() -> facade.trace("nope")).isInstanceOf(EvaluationNotFoundException.class);
    }

    @Test
    void aFailureInTheFeedNamesTheStageTheSenderAndTheRepository() {
        String id = facade.submit("acme/missing").evaluation().id();
        activity.received(EvaluationFailed.of(id, EvaluationFailed.Stage.FETCH, "Repository not found", Instant.now()));

        PipelineActivity.Entry failed = facade.activity(1, null).events().getFirst();
        assertThat(failed.type()).isEqualTo("FAILED");
        assertThat(failed.from()).isEqualTo("repo-fetcher-service");
        assertThat(failed.repository()).isEqualTo("acme/missing");
        assertThat(failed.detail()).isEqualTo("FETCH: Repository not found");
        assertThat(failed.to()).contains("notification-service");
    }

    @Test
    void unknownEvaluationIdsAreIgnored() {
        service.fail("does-not-exist", EvaluationFailed.Stage.FETCH, "x");
        assertThat(repository.count()).isZero();
    }
}
