package com.codeeval.notification.messaging;

import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.notification.persistence.TrackedEvaluation;
import com.codeeval.notification.persistence.TrackedEvaluationRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Remembers which repository each evaluation is for, so failure messages can name it. */
@Component
public class EvaluationRequestedConsumer extends AbstractEventConsumer<EvaluationRequested> {

    private final TrackedEvaluationRepository tracked;

    public EvaluationRequestedConsumer(ProcessedEventStore processed, TrackedEvaluationRepository tracked) {
        super(EvaluationRequested.class, processed);
        this.tracked = tracked;
    }

    @KafkaListener(topics = Topics.EVALUATION_REQUESTED, groupId = "notification-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationRequested event) {
        tracked.save(new TrackedEvaluation(event.evaluationId(), event.owner() + "/" + event.repository(),
                event.occurredAt()));
    }
}
