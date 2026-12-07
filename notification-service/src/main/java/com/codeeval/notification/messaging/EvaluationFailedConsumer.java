package com.codeeval.notification.messaging;

import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.notification.application.NotificationDispatcher;
import com.codeeval.notification.domain.NotificationFactory;
import com.codeeval.notification.persistence.TrackedEvaluation;
import com.codeeval.notification.persistence.TrackedEvaluationRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Notifies subscribers that an evaluation could not finish. */
@Component
public class EvaluationFailedConsumer extends AbstractEventConsumer<EvaluationFailed> {

    private final TrackedEvaluationRepository tracked;
    private final NotificationFactory notifications;
    private final NotificationDispatcher dispatcher;

    public EvaluationFailedConsumer(ProcessedEventStore processed, TrackedEvaluationRepository tracked,
                                    NotificationFactory notifications, NotificationDispatcher dispatcher) {
        super(EvaluationFailed.class, processed);
        this.tracked = tracked;
        this.notifications = notifications;
        this.dispatcher = dispatcher;
    }

    @KafkaListener(topics = Topics.EVALUATION_FAILED, groupId = "notification-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationFailed event) {
        String repository = tracked.findById(event.evaluationId())
                .map(TrackedEvaluation::getRepository)
                .orElse(null);
        dispatcher.dispatch(notifications.failed(event, repository));
    }
}
