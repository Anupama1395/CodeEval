package com.codeeval.analyzer.messaging;

import com.codeeval.analyzer.model.EvaluationReport;
import com.codeeval.analyzer.persistence.AnalysisRecord;
import com.codeeval.analyzer.persistence.AnalysisRecordRepository;
import com.codeeval.analyzer.suite.AnalyzerSuite;
import com.codeeval.analyzer.suite.AnalyzerSuites;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.EventMapper;
import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.events.messaging.EventPublisher;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** Consumes RepositoryFetched; stores the report and publishes EvaluationCompleted. */
@Component
public class RepositoryFetchedConsumer extends AbstractEventConsumer<RepositoryFetched> {

    private final AnalyzerSuites suites;
    private final AnalysisRecordRepository records;
    private final EventPublisher publisher;
    private final Clock clock;

    public RepositoryFetchedConsumer(ProcessedEventStore processed, AnalyzerSuites suites, AnalysisRecordRepository records,
                                     EventPublisher publisher, Clock clock) {
        super(RepositoryFetched.class, processed);
        this.suites = suites;
        this.records = records;
        this.publisher = publisher;
        this.clock = clock;
    }

    @KafkaListener(topics = Topics.REPOSITORY_FETCHED, groupId = "analyzer-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(RepositoryFetched fetched) {
        AnalyzerSuite suite = suites.forLanguage(fetched.snapshot().primaryLanguage());
        EvaluationReport report;
        try {
            report = suite.analyze(fetched.evaluationId(), fetched.snapshot());
        } catch (RuntimeException bug) {
            // Analysis is deterministic: retrying the same input would fail again. Report it instead
            // of leaving the evaluation stuck in ANALYZING.
            log.error("Analysis of {} failed", fetched.snapshot().fullName(), bug);
            publisher.publish(Topics.EVALUATION_FAILED, EvaluationFailed.of(fetched.evaluationId(),
                    EvaluationFailed.Stage.ANALYSIS, "Analysis error: " + bug.getMessage(), clock.instant()));
            return;
        }
        EvaluationCompleted completed = report.toEvent(clock.instant());
        records.save(new AnalysisRecord(report.evaluationId(), report.repository(), report.suite(), report.language(),
                report.overallScore(), report.grade().name(), EventMapper.INSTANCE.write(completed), clock.instant()));
        publisher.publish(Topics.EVALUATION_COMPLETED, completed);
    }
}
