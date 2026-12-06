package com.codeeval.events;

import java.util.List;

/** Score of one quality category (0–100) with the evidence behind it. */
public record CategoryResult(String category, int score, double weight, List<String> findings,
                             List<String> recommendations) {

    public CategoryResult {
        score = Math.max(0, Math.min(100, score));
        findings = findings == null ? List.of() : List.copyOf(findings);
        recommendations = recommendations == null ? List.of() : List.copyOf(recommendations);
    }
}
