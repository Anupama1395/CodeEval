package com.codeeval.submission.messaging;

import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.submission.application.EvaluationService;
import com.codeeval.submission.application.PipelineActivity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** EvaluationFailed → status FAILED with the stage and reason. */
@Component
public class EvaluationFailedListener extends AbstractEventConsumer<EvaluationFailed> {

    private final EvaluationService service;
    private final PipelineActivity activity;

    public EvaluationFailedListener(ProcessedEventStore processed, EvaluationService service, PipelineActivity activity) {
        super(EvaluationFailed.class, processed);
        this.service = service;
        this.activity = activity;
    }

    @KafkaListener(topics = Topics.EVALUATION_FAILED, groupId = "submission-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationFailed event) {
        service.fail(event.evaluationId(), event.stage(), event.reason());
        activity.received(event);   // same transaction: the feed shows each event once
    }
}
