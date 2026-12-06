package com.codeeval.events.messaging;

import com.codeeval.events.EventMapper;
import com.codeeval.events.IntegrationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends an event as JSON, keyed by evaluation id, and waits for the broker's acknowledgement
 * so a failure is reported to the caller instead of being lost.
 */
public class KafkaEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);
    private final KafkaTemplate<String, String> template;
    private final Duration timeout;

    public KafkaEventPublisher(KafkaTemplate<String, String> template, Duration timeout) {
        this.template = template;
        this.timeout = timeout;
    }

    @Override
    public void publish(String topic, IntegrationEvent event) {
        String json = EventMapper.INSTANCE.write(event);
        try {
            template.send(topic, event.evaluationId(), json).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Published {} to {} (evaluation {})", event.getClass().getSimpleName(), topic, event.evaluationId());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted while publishing to " + topic, e);
        } catch (ExecutionException | TimeoutException e) {
            throw new EventPublishException("Kafka did not accept the message for " + topic, e);
        }
    }
}
