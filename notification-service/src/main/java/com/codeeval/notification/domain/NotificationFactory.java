package com.codeeval.notification.domain;

import com.codeeval.events.CategoryResult;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EvaluationFailed;

import java.time.Instant;
import java.util.Comparator;
import java.util.Locale;

/** Turns integration events into human-readable notifications. */
public class NotificationFactory {

    private final String uiUrl;

    public NotificationFactory(String uiUrl) {
        this.uiUrl = uiUrl.endsWith("/") ? uiUrl.substring(0, uiUrl.length() - 1) : uiUrl;
    }

    public Notification completed(EvaluationCompleted event) {
        String title = String.format(Locale.ROOT, "%s scored %s (%.1f/100)", event.fullName(), event.grade(),
                event.overallScore());
        String message = event.categories().stream()
                .min(Comparator.comparingInt(CategoryResult::score))
                .map(weakest -> "Weakest area: " + weakest.category() + " (" + weakest.score() + "/100)"
                        + (weakest.recommendations().isEmpty() ? "" : ". Tip: " + weakest.recommendations().get(0)))
                .orElse("Evaluation complete.");
        return new Notification(event.evaluationId(), event.fullName(), Notification.Kind.COMPLETED, title, message,
                event.grade(), event.overallScore(), link(event.evaluationId()), event.occurredAt());
    }

    /**
     * @param repository the repository name, or {@code null} if this service has not seen the
     *                   EvaluationRequested event yet (topics are consumed independently, so a
     *                   failure can arrive first while the service is catching up)
     */
    public Notification failed(EvaluationFailed event, String repository) {
        String title = repository == null
                ? "Evaluation " + event.evaluationId() + " failed"
                : "Evaluation of " + repository + " failed";
        String message = "Stage " + event.stage() + ": " + event.reason();
        return new Notification(event.evaluationId(), repository, Notification.Kind.FAILED, title, message,
                null, null, link(event.evaluationId()), event.occurredAt());
    }

    /** A sample message that lets a user check a new subscription without evaluating anything. */
    public Notification test(String subscriptionName, Instant now) {
        return new Notification("test", "acme/example", Notification.Kind.TEST,
                "CodeEval test notification", "Subscription '" + subscriptionName + "' is working.",
                "A", 92.5, uiUrl, now);
    }

    private String link(String evaluationId) {
        return uiUrl + "/api/evaluations/" + evaluationId;
    }
}
