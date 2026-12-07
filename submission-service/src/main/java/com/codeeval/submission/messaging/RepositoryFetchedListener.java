package com.codeeval.submission.messaging;

import com.codeeval.events.RepositoryFetched;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.submission.application.EvaluationService;
import com.codeeval.submission.application.PipelineActivity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** RepositoryFetched → status ANALYZING (and store the repository's description, language and stars). */
@Component
public class RepositoryFetchedListener extends AbstractEventConsumer<RepositoryFetched> {

    private final EvaluationService service;
    private final PipelineActivity activity;

    public RepositoryFetchedListener(ProcessedEventStore processed, EvaluationService service, PipelineActivity activity) {
        super(RepositoryFetched.class, processed);
        this.service = service;
        this.activity = activity;
    }

    @KafkaListener(topics = Topics.REPOSITORY_FETCHED, groupId = "submission-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(RepositoryFetched event) {
        service.markAnalyzing(event);
        activity.received(event);   // same transaction: the feed shows each event once
    }
}
