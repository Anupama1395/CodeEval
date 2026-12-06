package com.codeeval.analyzer;

import com.codeeval.events.CommitInfo;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Test data: a fixed clock and a small builder for repository snapshots. */
public final class Fixtures {

    public static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Fixtures() {
    }

    public static Repo repo() {
        return new Repo();
    }

    public static final class Repo {
        private String language = "Java";
        private String readme = "";
        private List<String> paths = new ArrayList<>();
        private String license;
        private Instant pushedAt = NOW.minus(Duration.ofDays(2));
        private List<CommitInfo> commits = new ArrayList<>();
        private int stars;
        private boolean archived;
        private String description = "";
        private List<String> topics = List.of();

        public Repo language(String l) { language = l; return this; }
        public Repo readme(String r) { readme = r; return this; }
        public Repo paths(String... p) { paths = new ArrayList<>(List.of(p)); return this; }
        public Repo license(String l) { license = l; return this; }
        public Repo pushedDaysAgo(int d) { pushedAt = NOW.minus(Duration.ofDays(d)); return this; }
        public Repo stars(int s) { stars = s; return this; }
        public Repo archived() { archived = true; return this; }
        public Repo description(String d) { description = d; return this; }
        public Repo topics(String... t) { topics = List.of(t); return this; }
        public Repo commit(String author, int daysAgo) {
            commits.add(new CommitInfo("abc" + commits.size(), author, NOW.minus(Duration.ofDays(daysAgo)), "change"));
            return this;
        }

        public RepositorySnapshot build() {
            return new RepositorySnapshot("acme", "app", "acme/app", description, "https://github.com/acme/app", "main",
                    language, Map.of(), stars, 0, 0, license, topics, archived, NOW.minus(Duration.ofDays(400)), pushedAt,
                    paths, false, readme, commits);
        }
    }

    /** A README that passes every documentation check. */
    public static final String GOOD_README = "# App\n\nA demo application. " + "Lorem ipsum dolor sit amet. ".repeat(60)
            + "\n## Installation\n```bash\n./gradlew build\n```\n## Usage\nRun it.\n";
}
