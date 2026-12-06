package com.codeeval.fetcher.web;

import com.codeeval.fetcher.github.GitHubClient;
import com.codeeval.fetcher.github.GitHubProperties;
import com.codeeval.fetcher.source.CachingRepositorySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;

/** Operational REST endpoints of the fetcher: cache statistics and remaining GitHub quota. */
@RestController
@RequestMapping("/api/github")
public class GitHubStatusController {

    private final CachingRepositorySource cache;
    private final GitHubClient github;
    private final GitHubProperties props;

    public GitHubStatusController(CachingRepositorySource cache, GitHubClient github, GitHubProperties props) {
        this.cache = cache;
        this.github = github;
        this.props = props;
    }

    @GetMapping("/cache")
    public CachingRepositorySource.Stats cache() {
        return cache.stats();
    }

    @GetMapping("/rate-limit")
    public Map<String, Object> rateLimit() {
        JsonNode core = github.rateLimit().path("resources").path("core");
        return Map.of(
                "authenticated", props.hasToken(),
                "limit", core.path("limit").asInt(0),
                "remaining", core.path("remaining").asInt(0),
                "resetsAt", Instant.ofEpochSecond(core.path("reset").asLong(0)).toString());
    }
}
