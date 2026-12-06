package com.codeeval.fetcher.support;

import com.codeeval.events.IntegrationEvent;
import com.codeeval.events.messaging.EventPublisher;

import java.util.ArrayList;
import java.util.List;

public class RecordingPublisher implements EventPublisher {
    public record Sent(String topic, IntegrationEvent event) {
    }

    public final List<Sent> sent = new ArrayList<>();

    @Override
    public void publish(String topic, IntegrationEvent event) {
        sent.add(new Sent(topic, event));
    }
}
