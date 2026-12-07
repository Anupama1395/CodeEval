package com.codeeval.submission.messaging;

import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.submission.application.EvaluationService;
import com.codeeval.submission.application.PipelineActivity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** EvaluationCompleted → status COMPLETED with score, grade and report. */
@Component
public class EvaluationCompletedListener extends AbstractEventConsumer<EvaluationCompleted> {

    private final EvaluationService service;
    private final PipelineActivity activity;

    public EvaluationCompletedListener(ProcessedEventStore processed, EvaluationService service, PipelineActivity activity) {
        super(EvaluationCompleted.class, processed);
        this.service = service;
        this.activity = activity;
    }

    @KafkaListener(topics = Topics.EVALUATION_COMPLETED, groupId = "submission-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationCompleted event) {
        service.complete(event);
        activity.received(event);   // same transaction: the feed shows each event once
    }
}
