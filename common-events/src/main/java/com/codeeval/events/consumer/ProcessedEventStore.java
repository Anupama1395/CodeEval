package com.codeeval.events.consumer;

/**
 * Remembers which events a consumer has already handled. Kafka delivers at least once, so a
 * message can arrive twice (after a rebalance or a retry); this store makes handling idempotent.
 */
public interface ProcessedEventStore {

    boolean isProcessed(String consumer, String eventId);

    void markProcessed(String consumer, String eventId);
}
