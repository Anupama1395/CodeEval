package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

/** Are there automated tests, how many compared to the code, and is coverage tracked? */
public class TestingAnalyzer implements RepositoryAnalyzer {

    private final TestConvention convention;

    public TestingAnalyzer(TestConvention convention) {
        this.convention = convention;
    }

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        long tests = files.count(convention.isTestFile());
        long sources = files.count(p -> convention.isSourceFile().test(p) && !convention.isTestFile().test(p));
        double ratio = sources == 0 ? (tests > 0 ? 1.0 : 0.0) : (double) tests / sources;

        ScoreCard card = new ScoreCard(Category.TESTING)
                .check(tests > 0, 40, tests + " test files found (" + convention.ecosystem() + " conventions)",
                        "Add automated tests; none were found using " + convention.ecosystem() + " conventions");
        if (ratio >= 0.5) {
            card.add(30, String.format("Strong test-to-source ratio (%.2f)", ratio));
        } else if (ratio >= 0.2) {
            card.add(20, String.format("Reasonable test-to-source ratio (%.2f)", ratio));
        } else if (tests > 0) {
            card.add(10, String.format("Low test-to-source ratio (%.2f)", ratio))
                    .recommend("Increase test coverage: " + tests + " test files for " + sources + " source files");
        }
        return card
                .check(convention.hasSetup().test(files), 15, "Test setup found: " + convention.setupDescription(),
                        "Add " + convention.setupDescription())
                .check(files.hasRoot("codecov.yml", ".codecov.yml", ".coveragerc", ".nycrc", ".nycrc.json",
                                "sonar-project.properties") || files.any(p -> p.contains("jacoco")), 15,
                        "Coverage reporting is configured", "Track coverage (Codecov, JaCoCo, coverage.py or nyc)")
                .result();
    }
}
