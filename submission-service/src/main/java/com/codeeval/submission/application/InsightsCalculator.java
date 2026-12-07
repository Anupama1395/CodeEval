package com.codeeval.submission.application;

import com.codeeval.events.CategoryResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Turns completed evaluations into portfolio-wide insights for the Insights page: grade spread,
 * category averages with the best and weakest repository, languages, the score trend and the
 * recommendations that come up most often.
 * <p>
 * A pure function over plain records (no database, no Spring), so every number is unit tested.
 * Each repository counts once, by its most recent evaluation; the trend uses every evaluation.
 */
public final class InsightsCalculator {

    static final List<String> GRADES = List.of("A", "B", "C", "D", "F");
    static final int TREND_POINTS = 60;
    static final int TOP_RECOMMENDATIONS = 8;

    /** One completed evaluation, reduced to what the insights need. */
    public record Sample(String evaluationId, String repository, String language, double score, String grade,
                         Instant completedAt, List<CategoryResult> categories) {
        public Sample {
            categories = categories == null ? List.of() : categories;
        }
    }

    public record CategoryInsight(String category, double average, String bestRepository, int bestScore,
                                  String weakestRepository, int weakestScore) {
    }

    public record LanguageInsight(String language, int repositories, double averageScore) {
    }

    public record TrendPoint(Instant completedAt, double score, String repository, String evaluationId) {
    }

    public record Recommendation(String text, int repositories, String category) {
    }

    public record Insights(int repositories, int evaluations, Double averageScore, Double medianScore,
                           Map<String, Integer> grades, List<CategoryInsight> categories,
                           List<LanguageInsight> languages, List<TrendPoint> trend,
                           List<Recommendation> recommendations) {
    }

    private InsightsCalculator() {
    }

    /** @param samples completed evaluations in any order */
    public static Insights calculate(List<Sample> samples) {
        List<Sample> chronological = samples.stream()
                .filter(s -> s.completedAt() != null)
                .sorted(Comparator.comparing(Sample::completedAt))
                .toList();

        Map<String, Sample> latest = new LinkedHashMap<>();
        for (Sample s : chronological) {
            latest.put(s.repository().toLowerCase(), s);     // later evaluations replace earlier ones
        }
        List<Sample> current = List.copyOf(latest.values());

        return new Insights(current.size(), chronological.size(), average(current), median(current),
                grades(current), categories(current), languages(current), trend(chronological),
                recommendations(current));
    }

    private static Double average(List<Sample> samples) {
        return samples.isEmpty() ? null
                : round(samples.stream().mapToDouble(Sample::score).average().orElse(0));
    }

    private static Double median(List<Sample> samples) {
        if (samples.isEmpty()) return null;
        double[] scores = samples.stream().mapToDouble(Sample::score).sorted().toArray();
        int mid = scores.length / 2;
        return round(scores.length % 2 == 1 ? scores[mid] : (scores[mid - 1] + scores[mid]) / 2);
    }

    private static Map<String, Integer> grades(List<Sample> samples) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        GRADES.forEach(g -> counts.put(g, 0));
        samples.forEach(s -> counts.computeIfPresent(s.grade(), (g, n) -> n + 1));
        return counts;
    }

    private static List<CategoryInsight> categories(List<Sample> samples) {
        Map<String, List<Scored>> byCategory = new LinkedHashMap<>();
        for (Sample s : samples) {
            for (CategoryResult c : s.categories()) {
                byCategory.computeIfAbsent(c.category(), k -> new ArrayList<>()).add(new Scored(s.repository(), c.score()));
            }
        }
        return byCategory.entrySet().stream().map(e -> {
            List<Scored> rows = e.getValue();
            Scored best = rows.stream().max(Comparator.comparingInt(Scored::score)).orElseThrow();
            Scored weakest = rows.stream().min(Comparator.comparingInt(Scored::score)).orElseThrow();
            double avg = rows.stream().mapToInt(Scored::score).average().orElse(0);
            return new CategoryInsight(e.getKey(), round(avg), best.repository(), best.score(),
                    weakest.repository(), weakest.score());
        }).sorted(Comparator.comparingDouble(CategoryInsight::average).reversed()).toList();
    }

    private static List<LanguageInsight> languages(List<Sample> samples) {
        Map<String, List<Sample>> byLanguage = samples.stream().collect(Collectors.groupingBy(
                s -> s.language() == null || s.language().isBlank() ? "Unknown" : s.language(),
                LinkedHashMap::new, Collectors.toList()));
        return byLanguage.entrySet().stream()
                .map(e -> new LanguageInsight(e.getKey(), e.getValue().size(), average(e.getValue())))
                .sorted(Comparator.comparingInt(LanguageInsight::repositories).reversed()
                        .thenComparing(Comparator.comparingDouble(LanguageInsight::averageScore).reversed()))
                .toList();
    }

    private static List<TrendPoint> trend(List<Sample> chronological) {
        int from = Math.max(0, chronological.size() - TREND_POINTS);
        return chronological.subList(from, chronological.size()).stream()
                .map(s -> new TrendPoint(s.completedAt(), s.score(), s.repository(), s.evaluationId()))
                .toList();
    }

    /** The same advice given to several repositories is a pattern worth fixing first. */
    private static List<Recommendation> recommendations(List<Sample> samples) {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, String> categoryOf = new HashMap<>();
        for (Sample s : samples) {
            s.categories().stream()
                    .flatMap(c -> c.recommendations().stream().map(r -> Map.entry(r, c.category())))
                    .filter(entry -> Objects.nonNull(entry.getKey()) && !entry.getKey().isBlank())
                    .distinct()
                    .forEach(entry -> {
                        counts.merge(entry.getKey(), 1, Integer::sum);
                        categoryOf.putIfAbsent(entry.getKey(), entry.getValue());
                    });
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_RECOMMENDATIONS)
                .map(e -> new Recommendation(e.getKey(), e.getValue(), categoryOf.get(e.getKey())))
                .toList();
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private record Scored(String repository, int score) {
    }
}
