package com.codeeval.notification.domain;

import java.time.Instant;

/**
 * One message to tell subscribers about. Built from a Kafka event by {@link NotificationFactory};
 * channels decide how it looks and where it goes.
 */
public record Notification(String evaluationId, String repository, Kind kind, String title, String message,
                           String grade, Double score, String link, Instant occurredAt) {

    public enum Kind { COMPLETED, FAILED, TEST }
}
