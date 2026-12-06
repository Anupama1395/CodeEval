package com.codeeval.events.messaging;

import com.codeeval.events.IntegrationEvent;

/** Port for sending events, so business code does not depend on Kafka classes. */
public interface EventPublisher {

    void publish(String topic, IntegrationEvent event);
}
