package com.codeeval.events.consumer;

import com.codeeval.events.EventMapper;
import com.codeeval.events.IntegrationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Template Method for every Kafka consumer in CodeEval. The fixed algorithm is:
 * <ol>
 *   <li>read the JSON payload into the event type,</li>
 *   <li>skip it if this consumer already processed the same event id (idempotency),</li>
 *   <li>{@link #handle} it (the only step a subclass writes),</li>
 *   <li>remember the event id.</li>
 * </ol>
 * A payload that is not valid JSON throws {@code EventSerializationException}, which the error
 * handler sends straight to the dead-letter topic. Other exceptions are retried, then dead-lettered.
 */
public abstract class AbstractEventConsumer<E extends IntegrationEvent> {

    protected final Logger log = LoggerFactory.getLogger(getClass());
    private final Class<E> eventType;
    private final ProcessedEventStore processedEvents;

    protected AbstractEventConsumer(Class<E> eventType, ProcessedEventStore processedEvents) {
        this.eventType = eventType;
        this.processedEvents = processedEvents;
    }

    public final void consume(String payload) {
        E event = EventMapper.INSTANCE.read(payload, eventType);
        if (processedEvents.isProcessed(consumerName(), event.eventId())) {
            log.info("Duplicate {} ignored (event {})", eventType.getSimpleName(), event.eventId());
            return;
        }
        long start = System.nanoTime();
        handle(event);
        processedEvents.markProcessed(consumerName(), event.eventId());
        log.info("Handled {} for evaluation {} in {} ms", eventType.getSimpleName(), event.evaluationId(),
                (System.nanoTime() - start) / 1_000_000);
    }

    /** The business step for this event. */
    protected abstract void handle(E event);

    /** Name used in the processed-events table; one row per consumer and event. */
    protected String consumerName() {
        return getClass().getSimpleName();
    }
}
