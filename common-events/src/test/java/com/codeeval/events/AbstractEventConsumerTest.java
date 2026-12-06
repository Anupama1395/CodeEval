package com.codeeval.events;

import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.JdbcProcessedEventStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AbstractEventConsumerTest {

    private JdbcProcessedEventStore store;
    private RecordingConsumer consumer;

    static class RecordingConsumer extends AbstractEventConsumer<EvaluationRequested> {
        final List<String> handled = new ArrayList<>();
        RecordingConsumer(JdbcProcessedEventStore store) {
            super(EvaluationRequested.class, store);
        }
        @Override
        protected void handle(EvaluationRequested event) {
            if (event.owner().equals("boom")) throw new IllegalStateException("failed");
            handled.add(event.evaluationId());
        }
    }

    @BeforeEach
    void setUp() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        store = new JdbcProcessedEventStore(new JdbcTemplate(ds), Clock.systemUTC());
        consumer = new RecordingConsumer(store);
    }

    private String json(String evaluationId, String owner) {
        return EventMapper.INSTANCE.write(EvaluationRequested.of(evaluationId, owner, "app", Instant.now()));
    }

    @Test
    void handlesAnEventOnceEvenWhenKafkaDeliversItTwice() {
        consumer.consume(json("e1", "acme"));
        consumer.consume(json("e1", "acme"));

        assertThat(consumer.handled).containsExactly("e1");
        assertThat(store.isProcessed("RecordingConsumer", "e1:requested")).isTrue();
    }

    @Test
    void aFailedEventIsNotMarkedSoTheRetryRunsAgain() {
        assertThatThrownBy(() -> consumer.consume(json("e2", "boom"))).isInstanceOf(IllegalStateException.class);

        assertThat(store.isProcessed("RecordingConsumer", "e2:requested")).isFalse();
    }

    @Test
    void markingTwiceIsHarmless() {
        store.markProcessed("c", "x");
        store.markProcessed("c", "x");
        assertThat(store.isProcessed("c", "x")).isTrue();
    }
}
