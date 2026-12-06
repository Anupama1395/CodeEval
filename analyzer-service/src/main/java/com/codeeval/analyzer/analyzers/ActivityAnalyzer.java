package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.CommitInfo;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Is the project maintained, and by more than one person? Uses a Clock so tests are repeatable. */
public class ActivityAnalyzer implements RepositoryAnalyzer {

    private final Clock clock;

    public ActivityAnalyzer(Clock clock) {
        this.clock = clock;
    }

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        Instant now = clock.instant();
        ScoreCard card = new ScoreCard(Category.ACTIVITY);

        if (repo.pushedAt() == null) {
            card.recommend("No pushes recorded");
        } else {
            long days = Math.max(0, Duration.between(repo.pushedAt(), now).toDays());
            if (days <= 30) card.add(45, "Updated in the last 30 days (" + days + " days ago)");
            else if (days <= 90) card.add(30, "Updated in the last 3 months (" + days + " days ago)");
            else if (days <= 365) card.add(15, "Updated in the last year (" + days + " days ago)");
            else card.recommend("No updates for " + days + " days; the project may be unmaintained");
        }

        Instant ninetyDaysAgo = now.minus(Duration.ofDays(90));
        long recent = repo.recentCommits().stream()
                .filter(c -> c.date() != null && c.date().isAfter(ninetyDaysAgo)).count();
        if (recent >= 10) card.add(25, recent + " commits in the last 90 days");
        else if (recent >= 3) card.add(15, recent + " commits in the last 90 days");
        else if (recent >= 1) card.add(5, recent + " commit(s) in the last 90 days");

        long authors = repo.recentCommits().stream().map(CommitInfo::author).filter(Objects::nonNull).distinct().count();
        if (authors >= 3) card.add(30, authors + " different authors in recent commits");
        else if (authors == 2) card.add(20, "2 different authors in recent commits");
        else if (authors == 1) card.add(10, "Single author in recent commits").recommend("Invite more contributors (bus factor is 1)");

        if (repo.archived()) {
            card.capAt(20, "Repository is archived (read-only)").recommend("Archived repositories receive no fixes");
        }
        return card.result();
    }
}
