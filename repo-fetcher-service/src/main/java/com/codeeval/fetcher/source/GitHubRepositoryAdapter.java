package com.codeeval.fetcher.source;

import com.codeeval.events.CommitInfo;
import com.codeeval.events.RepositorySnapshot;
import com.codeeval.fetcher.github.GitHubClient;
import com.codeeval.fetcher.github.GitHubProperties;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adapter: makes the GitHub REST API look like a {@link RepositorySource}. GitHub's model is
 * five separate JSON documents with GitHub field names (stargazers_count, spdx_id, ...); CodeEval
 * needs one {@link RepositorySnapshot}. All knowledge of GitHub's JSON lives in this class.
 */
public class GitHubRepositoryAdapter implements RepositorySource {

    private final GitHubClient github;
    private final GitHubProperties props;

    public GitHubRepositoryAdapter(GitHubClient github, GitHubProperties props) {
        this.github = github;
        this.props = props;
    }

    @Override
    public RepositorySnapshot fetch(RepositoryCoordinates repository) {
        String owner = repository.owner();
        String name = repository.name();

        JsonNode repo = github.repository(owner, name);
        String branch = text(repo, "default_branch", "main");
        JsonNode tree = github.tree(owner, name, branch);
        String readme = github.readme(owner, name).orElse("");

        return new RepositorySnapshot(
                text(repo.path("owner"), "login", owner),
                text(repo, "name", name),
                text(repo, "full_name", repository.fullName()),
                text(repo, "description", ""),
                text(repo, "html_url", "https://github.com/" + repository.fullName()),
                branch,
                text(repo, "language", null),
                languages(github.languages(owner, name)),
                repo.path("stargazers_count").asInt(0),
                repo.path("forks_count").asInt(0),
                repo.path("open_issues_count").asInt(0),
                text(repo.path("license"), "spdx_id", null),
                strings(repo.path("topics")),
                repo.path("archived").asBoolean(false),
                instant(repo, "created_at"),
                instant(repo, "pushed_at"),
                paths(tree),
                tree.path("truncated").asBoolean(false) || tree.path("tree").size() > props.maxPaths(),
                readme.length() > props.maxReadmeChars() ? readme.substring(0, props.maxReadmeChars()) : readme,
                commits(github.commits(owner, name, props.commitSample())));
    }

    /**
     * All paths, limited to maxPaths. GitHub sorts the tree alphabetically, so a plain cut-off
     * could drop root files such as LICENSE or gradlew in a large repository. Root entries come
     * first, then first-level entries and .github/, then the rest in GitHub's order.
     */
    private List<String> paths(JsonNode tree) {
        List<String> root = new ArrayList<>();
        List<String> near = new ArrayList<>();
        List<String> rest = new ArrayList<>();
        for (JsonNode entry : tree.path("tree")) {
            String path = entry.path("path").asString("");
            // Directories get a trailing slash so analyzers can tell "docs/" from a file called "docs".
            String p = "tree".equals(entry.path("type").asString("")) ? path + "/" : path;
            long depth = depth(p);
            (depth == 0 ? root : depth == 1 || p.startsWith(".github/") ? near : rest).add(p);
        }
        List<String> paths = new ArrayList<>(props.maxPaths());
        for (List<String> group : List.of(root, near, rest)) {
            group.stream().limit(Math.max(0, props.maxPaths() - paths.size())).forEach(paths::add);
        }
        return paths;
    }

    private static long depth(String path) {
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        return p.chars().filter(c -> c == '/').count();
    }

    private static Map<String, Long> languages(JsonNode node) {
        Map<String, Long> languages = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> e : node.properties()) {
            languages.put(e.getKey(), e.getValue().asLong(0));
        }
        return languages;
    }

    private static List<CommitInfo> commits(JsonNode node) {
        List<CommitInfo> commits = new ArrayList<>();
        for (JsonNode c : node) {
            JsonNode commit = c.path("commit");
            String author = c.path("author").isObject()
                    ? text(c.path("author"), "login", null)
                    : text(commit.path("author"), "name", "unknown");
            String message = text(commit, "message", "");
            String sha = text(c, "sha", "");
            commits.add(new CommitInfo(sha.length() > 7 ? sha.substring(0, 7) : sha, author,
                    instant(commit.path("author"), "date"), message.lines().findFirst().orElse("")));
        }
        return commits;
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(v -> values.add(v.asString("")));
        return values;
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? fallback : value.asString(fallback);
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field, null);
        return value == null || value.isBlank() ? null : Instant.parse(value);
    }
}
