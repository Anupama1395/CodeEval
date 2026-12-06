package com.codeeval.fetcher.support;

import com.codeeval.events.consumer.ProcessedEventStore;

import java.util.HashSet;
import java.util.Set;

public class InMemoryProcessedEventStore implements ProcessedEventStore {
    private final Set<String> seen = new HashSet<>();

    @Override
    public boolean isProcessed(String consumer, String eventId) {
        return seen.contains(consumer + "|" + eventId);
    }

    @Override
    public void markProcessed(String consumer, String eventId) {
        seen.add(consumer + "|" + eventId);
    }
}
