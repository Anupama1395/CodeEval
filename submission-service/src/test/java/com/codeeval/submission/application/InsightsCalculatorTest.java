package com.codeeval.submission.application;

import com.codeeval.events.CategoryResult;
import com.codeeval.submission.application.InsightsCalculator.Insights;
import com.codeeval.submission.application.InsightsCalculator.Sample;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InsightsCalculatorTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    private static CategoryResult category(String name, int score, String... recommendations) {
        return new CategoryResult(name, score, 0.2, List.of(), List.of(recommendations));
    }

    private static Sample sample(String id, String repo, String language, double score, String grade, int minutes,
                                 CategoryResult... categories) {
        return new Sample(id, repo, language, score, grade, T0.plusSeconds(60L * minutes), List.of(categories));
    }

    @Test
    void eachRepositoryCountsOnceByItsLatestEvaluation() {
        Insights insights = InsightsCalculator.calculate(List.of(
                sample("e1", "acme/app", "Java", 50, "D", 1, category("Testing", 40, "Add tests")),
                sample("e2", "acme/app", "Java", 80, "B", 5, category("Testing", 90)),
                sample("e3", "acme/lib", "Python", 90, "A", 3, category("Testing", 70, "Add tests"))));

        assertThat(insights.repositories()).isEqualTo(2);
        assertThat(insights.evaluations()).isEqualTo(3);
        assertThat(insights.averageScore()).isEqualTo(85.0);
        assertThat(insights.medianScore()).isEqualTo(85.0);
        assertThat(insights.grades()).containsExactly(
                java.util.Map.entry("A", 1), java.util.Map.entry("B", 1), java.util.Map.entry("C", 0),
                java.util.Map.entry("D", 0), java.util.Map.entry("F", 0));
        // the old "Add tests" advice for acme/app no longer counts, only acme/lib's
        assertThat(insights.recommendations()).singleElement()
                .satisfies(r -> assertThat(r.repositories()).isEqualTo(1));
    }

    @Test
    void categoriesAreAveragedWithBestAndWeakestRepository() {
        Insights insights = InsightsCalculator.calculate(List.of(
                sample("e1", "a/one", "Go", 70, "B", 1, category("Testing", 100), category("Documentation", 40)),
                sample("e2", "a/two", "Go", 60, "C", 2, category("Testing", 50), category("Documentation", 60))));

        assertThat(insights.categories()).extracting(InsightsCalculator.CategoryInsight::category)
                .containsExactly("Testing", "Documentation");           // highest average first
        InsightsCalculator.CategoryInsight testing = insights.categories().getFirst();
        assertThat(testing.average()).isEqualTo(75.0);
        assertThat(testing.bestRepository()).isEqualTo("a/one");
        assertThat(testing.weakestRepository()).isEqualTo("a/two");
        assertThat(testing.weakestScore()).isEqualTo(50);
    }

    @Test
    void languagesTrendAndRepeatedAdviceAreReported() {
        Insights insights = InsightsCalculator.calculate(List.of(
                sample("e3", "x/c", null, 40, "D", 9, category("CI/CD", 20, "Add a CI workflow")),
                sample("e1", "x/a", "Java", 90, "A", 1, category("CI/CD", 30, "Add a CI workflow", "Add a CI workflow")),
                sample("e2", "x/b", "Java", 70, "B", 4, category("Documentation", 50, "Add a README"))));

        assertThat(insights.languages()).extracting(InsightsCalculator.LanguageInsight::language)
                .containsExactly("Java", "Unknown");
        assertThat(insights.languages().getFirst().averageScore()).isEqualTo(80.0);
        assertThat(insights.trend()).extracting(InsightsCalculator.TrendPoint::evaluationId)
                .containsExactly("e1", "e2", "e3");                     // oldest first
        assertThat(insights.recommendations().getFirst().text()).isEqualTo("Add a CI workflow");
        assertThat(insights.recommendations().getFirst().repositories()).isEqualTo(2);  // counted once per repo
        assertThat(insights.recommendations().getFirst().category()).isEqualTo("CI/CD");
        assertThat(insights.medianScore()).isEqualTo(70.0);
    }

    @Test
    void noEvaluationsGivesEmptyInsights() {
        Insights insights = InsightsCalculator.calculate(List.of());
        assertThat(insights.repositories()).isZero();
        assertThat(insights.averageScore()).isNull();
        assertThat(insights.categories()).isEmpty();
        assertThat(insights.grades()).containsKeys("A", "B", "C", "D", "F");
    }
}
