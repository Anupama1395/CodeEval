package com.codeeval.analyzer.messaging;

import com.codeeval.analyzer.Fixtures;
import com.codeeval.analyzer.persistence.AnalysisRecord;
import com.codeeval.analyzer.persistence.AnalysisRecordRepository;
import com.codeeval.analyzer.suite.AnalyzerSuites;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EventMapper;
import com.codeeval.events.IntegrationEvent;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.events.messaging.EventPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RepositoryFetchedConsumerTest {

    private final AnalysisRecordRepository records = mock(AnalysisRecordRepository.class);
    private final EventPublisher publisher = mock(EventPublisher.class);
    private final ProcessedEventStore processed = new ProcessedEventStore() {
        final Set<String> seen = new HashSet<>();
        public boolean isProcessed(String c, String id) { return seen.contains(id); }
        public void markProcessed(String c, String id) { seen.add(id); }
    };
    private final RepositoryFetchedConsumer consumer = new RepositoryFetchedConsumer(processed,
            new AnalyzerSuites(Fixtures.CLOCK), records, publisher, Fixtures.CLOCK);

    @Test
    void storesTheReportAndPublishesEvaluationCompletedOnce() {
        String payload = EventMapper.INSTANCE.write(RepositoryFetched.of("e1",
                Fixtures.repo().readme(Fixtures.GOOD_README).paths("README.md").build(), 100, false, Fixtures.NOW));

        consumer.onMessage(payload);
        consumer.onMessage(payload); // redelivery

        ArgumentCaptor<IntegrationEvent> event = ArgumentCaptor.forClass(IntegrationEvent.class);
        verify(publisher, times(1)).publish(eq(Topics.EVALUATION_COMPLETED), event.capture());
        EvaluationCompleted completed = (EvaluationCompleted) event.getValue();
        assertThat(completed.evaluationId()).isEqualTo("e1");
        assertThat(completed.suite()).isEqualTo("JVM (Java/Kotlin)");
        assertThat(completed.categories()).hasSize(6);
        verify(records, times(1)).save(any(AnalysisRecord.class));
    }
}
