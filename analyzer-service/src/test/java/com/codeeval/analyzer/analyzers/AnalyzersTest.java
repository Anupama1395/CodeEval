package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.Fixtures;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyzersTest {

    private static CategoryResult run(RepositoryAnalyzer analyzer, RepositorySnapshot repo) {
        return analyzer.analyze(repo, FileIndex.of(repo.paths()));
    }

    @Nested
    class Documentation {
        @Test
        void aCompleteReadmeScoresFull() {
            CategoryResult r = run(new DocumentationAnalyzer(), Fixtures.repo().readme(Fixtures.GOOD_README).paths("README.md").build());
            assertThat(r.score()).isEqualTo(100);
            assertThat(r.recommendations()).isEmpty();
        }

        @Test
        void noReadmeScoresZeroWithAdvice() {
            CategoryResult r = run(new DocumentationAnalyzer(), Fixtures.repo().paths("src/").build());
            assertThat(r.score()).isZero();
            assertThat(r.recommendations()).anyMatch(s -> s.contains("Add a README"));
        }
    }

    @Nested
    class Testing {
        @Test
        void countsJvmTestsAndRatio() {
            RepositorySnapshot repo = Fixtures.repo().paths("src/main/java/A.java", "src/main/java/B.java",
                    "src/test/java/ATest.java", "codecov.yml").build();
            CategoryResult r = run(new TestingAnalyzer(TestConvention.JVM), repo);
            // 40 tests present + 30 ratio 1:1 + 15 layout + 15 coverage
            assertThat(r.score()).isEqualTo(100);
            assertThat(r.findings().getFirst()).contains("1 test files");
        }

        @Test
        void pythonRulesFindPytestFiles() {
            RepositorySnapshot repo = Fixtures.repo().language("Python")
                    .paths("app/core.py", "app/util.py", "app/io.py", "app/cli.py", "app/db.py", "tests/test_core.py", "pytest.ini").build();
            CategoryResult r = run(new TestingAnalyzer(TestConvention.PYTHON), repo);
            // 40 + 20 (ratio 1/5 = 0.2) + 15 pytest.ini; no coverage
            assertThat(r.score()).isEqualTo(75);
        }

        @Test
        void testFilesAreNotCountedAsSourceFiles() {
            // 4 source files and 2 tests under the generic rules (whose source pattern also matches tests)
            RepositorySnapshot repo = Fixtures.repo().language("Go")
                    .paths("main.go", "util.go", "db.go", "api.go", "tests/main_test.go", "tests/api_test.go").build();
            CategoryResult r = run(new TestingAnalyzer(TestConvention.GENERIC), repo);
            assertThat(r.findings()).anyMatch(f -> f.contains("(0.50)"));
        }

        @Test
        void javaRulesDoNotCountPythonTests() {
            RepositorySnapshot repo = Fixtures.repo().paths("tests/test_core.py", "core.py").build();
            assertThat(run(new TestingAnalyzer(TestConvention.JVM), repo).score()).isZero();
        }
    }

    @Nested
    class Structure {
        @Test
        void wellStructuredJvmProject() {
            RepositorySnapshot repo = Fixtures.repo().paths("build.gradle", ".gitignore", "src/", "src/main/java/A.java", ".editorconfig").build();
            assertThat(run(new StructureAnalyzer(BuildConvention.JVM), repo).score()).isEqualTo(100);
        }

        @Test
        void crowdedRootLosesPoints() {
            String[] files = new String[40];
            for (int i = 0; i < files.length; i++) files[i] = "file" + i + ".txt";
            CategoryResult r = run(new StructureAnalyzer(BuildConvention.GENERIC), Fixtures.repo().paths(files).build());
            assertThat(r.score()).isZero();
            assertThat(r.recommendations()).anyMatch(s -> s.contains("crowded"));
        }
    }

    @Nested
    class Ci {
        @Test
        void githubActionsDependabotAndDocker() {
            RepositorySnapshot repo = Fixtures.repo().paths(".github/workflows/build.yml", ".github/workflows/release.yml",
                    ".github/dependabot.yml", "Dockerfile").build();
            assertThat(run(new CiAnalyzer(), repo).score()).isEqualTo(100);
        }

        @Test
        void noCiAtAll() {
            CategoryResult r = run(new CiAnalyzer(), Fixtures.repo().paths("README.md").build());
            assertThat(r.score()).isZero();
            assertThat(r.recommendations()).hasSize(3);
        }
    }

    @Nested
    class Activity {
        @Test
        void recentlyPushedByManyAuthors() {
            Fixtures.Repo repo = Fixtures.repo().pushedDaysAgo(3);
            for (int i = 0; i < 12; i++) repo.commit("dev" + (i % 4), i);
            assertThat(run(new ActivityAnalyzer(Fixtures.CLOCK), repo.build()).score()).isEqualTo(100);
        }

        @Test
        void abandonedSingleAuthorProject() {
            RepositorySnapshot repo = Fixtures.repo().pushedDaysAgo(900).commit("solo", 900).build();
            CategoryResult r = run(new ActivityAnalyzer(Fixtures.CLOCK), repo);
            assertThat(r.score()).isEqualTo(10);
            assertThat(r.recommendations()).anyMatch(s -> s.contains("unmaintained"));
        }

        @Test
        void archivedRepositoriesAreCapped() {
            Fixtures.Repo repo = Fixtures.repo().pushedDaysAgo(1).archived();
            for (int i = 0; i < 10; i++) repo.commit("dev" + i, i);
            assertThat(run(new ActivityAnalyzer(Fixtures.CLOCK), repo.build()).score()).isEqualTo(20);
        }
    }

    @Nested
    class Community {
        @Test
        void fullyWelcomingProject() {
            RepositorySnapshot repo = Fixtures.repo().license("MIT").description("Demo").topics("java").stars(120)
                    .paths("CONTRIBUTING.md", ".github/CODE_OF_CONDUCT.md", ".github/ISSUE_TEMPLATE/bug.md").build();
            assertThat(run(new CommunityAnalyzer(), repo).score()).isEqualTo(100);
        }

        @Test
        void licenseFileCountsEvenWhenGitHubCannotIdentifyIt() {
            CategoryResult r = run(new CommunityAnalyzer(), Fixtures.repo().paths("LICENSE.txt").build());
            assertThat(r.score()).isEqualTo(30);
        }
    }
}
