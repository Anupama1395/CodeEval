package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.Fixtures;
import com.codeeval.analyzer.model.EvaluationReport;
import com.codeeval.events.CategoryResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyzerSuiteTest {

    private final AnalyzerSuites suites = new AnalyzerSuites(Fixtures.CLOCK);

    @Test
    void picksTheSuiteFromThePrimaryLanguage() {
        assertThat(suites.forLanguage("Java")).isInstanceOf(JvmSuite.class);
        assertThat(suites.forLanguage("Kotlin")).isInstanceOf(JvmSuite.class);
        assertThat(suites.forLanguage("python")).isInstanceOf(PythonSuite.class);
        assertThat(suites.forLanguage("TypeScript")).isInstanceOf(JavaScriptSuite.class);
        assertThat(suites.forLanguage("Rust")).isInstanceOf(GenericSuite.class);
        assertThat(suites.forLanguage(null)).isInstanceOf(GenericSuite.class);
    }

    @Test
    void everySuiteProducesAllSixCategories() {
        for (String language : new String[]{"Java", "Python", "JavaScript", "Go"}) {
            EvaluationReport report = suites.forLanguage(language).analyze("e1", Fixtures.repo().language(language).build());
            assertThat(report.categories()).extracting(CategoryResult::category)
                    .containsExactly("Documentation", "Testing", "Structure", "CI/CD", "Activity", "Community");
        }
    }

    @Test
    void theSameRepositoryIsJudgedByItsOwnEcosystemRules() {
        var repo = Fixtures.repo().language("Python").paths("pkg/__init__.py", "pkg/core.py", "tests/test_core.py").build();

        int pythonTesting = suites.forLanguage("Python").analyze("e1", repo).categories().get(1).score();
        int jvmTesting = new JvmSuite(Fixtures.CLOCK).analyze("e1", repo).categories().get(1).score();

        assertThat(pythonTesting).isGreaterThan(0);
        assertThat(jvmTesting).isZero();
    }

    @Test
    void suiteHooksAddEcosystemNotes() {
        var js = Fixtures.repo().language("JavaScript").paths("package.json", "src/index.js").build();
        assertThat(suites.forLanguage("JavaScript").analyze("e1", js).notes()).contains("No lockfile: installs are not reproducible");

        var go = Fixtures.repo().language("Go").paths("go.mod").build();
        assertThat(suites.forLanguage("Go").analyze("e1", go).notes()).anyMatch(n -> n.contains("generic rules"));
    }

    @Test
    void anExemplaryJavaRepositoryGetsAnA() {
        Fixtures.Repo repo = Fixtures.repo().readme(Fixtures.GOOD_README).license("Apache-2.0").description("Demo").topics("java")
                .stars(500).paths("README.md", "LICENSE", "CONTRIBUTING.md", "CODE_OF_CONDUCT.md", ".gitignore", ".editorconfig",
                        "build.gradle", "gradlew", "src/", "src/main/java/App.java", "src/test/java/AppTest.java",
                        ".github/workflows/ci.yml", ".github/dependabot.yml", ".github/ISSUE_TEMPLATE/bug.md", "Dockerfile", "codecov.yml");
        for (int i = 0; i < 15; i++) repo.commit("dev" + (i % 5), i);

        EvaluationReport report = suites.forLanguage("Java").analyze("e1", repo.build());

        assertThat(report.grade().name()).isEqualTo("A");
        assertThat(report.notes()).isEmpty();
    }
}
