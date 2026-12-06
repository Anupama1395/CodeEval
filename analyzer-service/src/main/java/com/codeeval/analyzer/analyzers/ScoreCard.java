package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.events.CategoryResult;

import java.util.ArrayList;
import java.util.List;

/** Collects points, findings (what was found) and recommendations (what is missing) for one category. */
final class ScoreCard {

    private final Category category;
    private int score;
    private final List<String> findings = new ArrayList<>();
    private final List<String> recommendations = new ArrayList<>();

    ScoreCard(Category category) {
        this.category = category;
    }

    /** Adds the points and the finding if the check passed; otherwise records the recommendation. */
    ScoreCard check(boolean passed, int points, String finding, String recommendation) {
        if (passed) {
            score += points;
            findings.add(finding);
        } else if (recommendation != null) {
            recommendations.add(recommendation);
        }
        return this;
    }

    ScoreCard add(int points, String finding) {
        score += points;
        findings.add(finding);
        return this;
    }

    ScoreCard recommend(String recommendation) {
        recommendations.add(recommendation);
        return this;
    }

    ScoreCard capAt(int maximum, String reason) {
        if (score > maximum) {
            score = maximum;
            findings.add(reason);
        }
        return this;
    }

    CategoryResult result() {
        return new CategoryResult(category.label(), Math.min(100, score), category.weight(), findings, recommendations);
    }
}
