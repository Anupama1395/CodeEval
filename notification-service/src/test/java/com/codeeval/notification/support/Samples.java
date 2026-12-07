package com.codeeval.notification.support;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.notification.domain.Notification;
import com.codeeval.notification.domain.NotificationFactory;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;
import com.codeeval.notification.persistence.Subscription;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class Samples {

    public static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final NotificationFactory FACTORY = new NotificationFactory("http://localhost:8090/");

    private Samples() {
    }

    public static EvaluationCompleted completed(String id, String repository, String grade, double score) {
        return new EvaluationCompleted(EvaluationCompleted.idFor(id), id, repository, "JVM (Java/Kotlin)", "Java", score,
                grade, List.of(
                new CategoryResult("Documentation", 90, 0.2, List.of("README found"), List.of()),
                new CategoryResult("Testing", 40, 0.25, List.of("Few tests"), List.of("Add unit tests for core classes"))),
                List.of(), NOW);
    }

    public static EvaluationFailed failed(String id) {
        return EvaluationFailed.of(id, EvaluationFailed.Stage.FETCH, "Repository acme/missing was not found", NOW);
    }

    public static Notification notification(String repository, Notification.Kind kind, String grade) {
        return new Notification("e1", repository, kind, "title", "message", grade, null, "http://x", NOW);
    }

    public static Subscription subscription(String filter, NotifyOn notifyOn, String url) {
        return new Subscription("sub " + filter, filter, url, WebhookFormat.JSON, notifyOn, NOW);
    }

    public static ProcessedEventStore memoryStore() {
        return new ProcessedEventStore() {
            final Set<String> seen = new HashSet<>();
            public boolean isProcessed(String consumer, String id) { return seen.contains(consumer + id); }
            public void markProcessed(String consumer, String id) { seen.add(consumer + id); }
        };
    }
}
