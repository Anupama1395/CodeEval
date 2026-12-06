package com.codeeval.events;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventMapperTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Test
    void roundTripsANestedEventWithDates() {
        RepositorySnapshot snapshot = new RepositorySnapshot("acme", "app", "acme/app", "demo", "https://github.com/acme/app",
                "main", "Java", Map.of("Java", 1200L), 5, 1, 0, "MIT", List.of("demo"), false, NOW, NOW,
                List.of("README.md", "src/Main.java"), false, "# App",
                List.of(new CommitInfo("abc", "ann", NOW, "init")));
        RepositoryFetched event = RepositoryFetched.of("e1", snapshot, 120, false, NOW);

        String json = EventMapper.INSTANCE.write(event);
        RepositoryFetched back = EventMapper.INSTANCE.read(json, RepositoryFetched.class);

        assertThat(back).isEqualTo(event);
        assertThat(back.eventId()).isEqualTo("e1:fetched");
    }

    @Test
    void ignoresFieldsAddedByANewerProducer() {
        String json = """
                {"eventId":"e1:requested","evaluationId":"e1","owner":"acme","repository":"app",
                 "occurredAt":"2026-12-06T10:00:00Z","priority":"high"}""";

        EvaluationRequested event = EventMapper.INSTANCE.read(json, EvaluationRequested.class);

        assertThat(event.owner()).isEqualTo("acme");
    }

    @Test
    void reportsUnreadableJsonAsASerializationError() {
        assertThatThrownBy(() -> EventMapper.INSTANCE.read("{not json", EvaluationRequested.class))
                .isInstanceOf(EventSerializationException.class);
    }

    @Test
    void eventIdsAreDeterministicSoRetriesCanBeDetected() {
        assertThat(EvaluationRequested.of("e1", "a", "b", NOW).eventId())
                .isEqualTo(EvaluationRequested.of("e1", "a", "b", NOW.plusSeconds(5)).eventId());
        assertThat(EvaluationFailed.of("e1", EvaluationFailed.Stage.FETCH, "x", NOW).eventId()).isEqualTo("e1:failed-fetch");
    }

    @Test
    void categoryScoresAreClampedToZeroToHundred() {
        assertThat(new CategoryResult("x", 140, 0.1, null, null).score()).isEqualTo(100);
        assertThat(new CategoryResult("x", -5, 0.1, null, null).score()).isZero();
    }
}
