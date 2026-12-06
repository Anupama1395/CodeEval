package com.codeeval.events;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Everything the analyzer needs about a repository, collected once from the GitHub API.
 * The analyzer never calls GitHub itself.
 */
public record RepositorySnapshot(
        String owner,
        String name,
        String fullName,
        String description,
        String htmlUrl,
        String defaultBranch,
        String primaryLanguage,
        Map<String, Long> languages,
        int stars,
        int forks,
        int openIssues,
        String license,
        List<String> topics,
        boolean archived,
        Instant createdAt,
        Instant pushedAt,
        List<String> paths,
        boolean treeTruncated,
        String readme,
        List<CommitInfo> recentCommits) {

    public RepositorySnapshot {
        languages = languages == null ? Map.of() : Map.copyOf(languages);
        topics = topics == null ? List.of() : List.copyOf(topics);
        paths = paths == null ? List.of() : List.copyOf(paths);
        recentCommits = recentCommits == null ? List.of() : List.copyOf(recentCommits);
        readme = readme == null ? "" : readme;
    }
}
