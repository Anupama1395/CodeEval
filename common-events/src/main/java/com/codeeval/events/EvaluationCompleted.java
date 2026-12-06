package com.codeeval.events;

import java.time.Instant;
import java.util.List;

/** The analysis finished; carries the full report. */
public record EvaluationCompleted(String eventId, String evaluationId, String fullName, String suite,
                                  String primaryLanguage, double overallScore, String grade,
                                  List<CategoryResult> categories, List<String> notes,
                                  Instant occurredAt) implements IntegrationEvent {

    public EvaluationCompleted {
        categories = categories == null ? List.of() : List.copyOf(categories);
        notes = notes == null ? List.of() : List.copyOf(notes);
    }

    public static String idFor(String evaluationId) {
        return IntegrationEvent.idFor(evaluationId, "completed");
    }
}
