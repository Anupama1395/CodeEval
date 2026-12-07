package com.codeeval.notification.messaging;

import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.AbstractEventConsumer;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.notification.application.NotificationDispatcher;
import com.codeeval.notification.domain.NotificationFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notifies subscribers of a finished evaluation. Its own consumer group means Kafka gives this
 * service its own copy of every EvaluationCompleted event; the submission service still gets
 * its copy, unchanged (Observer / publish-subscribe).
 */
@Component
public class EvaluationCompletedConsumer extends AbstractEventConsumer<EvaluationCompleted> {

    private final NotificationFactory notifications;
    private final NotificationDispatcher dispatcher;

    public EvaluationCompletedConsumer(ProcessedEventStore processed, NotificationFactory notifications,
                                       NotificationDispatcher dispatcher) {
        super(EvaluationCompleted.class, processed);
        this.notifications = notifications;
        this.dispatcher = dispatcher;
    }

    @KafkaListener(topics = Topics.EVALUATION_COMPLETED, groupId = "notification-service")
    @Transactional
    public void onMessage(String payload) {
        consume(payload);
    }

    @Override
    protected void handle(EvaluationCompleted event) {
        dispatcher.dispatch(notifications.completed(event));
    }
}
