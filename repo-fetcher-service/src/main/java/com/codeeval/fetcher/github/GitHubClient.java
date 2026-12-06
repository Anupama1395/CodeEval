package com.codeeval.fetcher.github;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

import java.net.http.HttpClient;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Thin HTTP client for the public GitHub REST API (https://docs.github.com/rest). It returns
 * GitHub's own JSON and translates HTTP errors into CodeEval exceptions. Mapping the JSON to
 * CodeEval's model is the adapter's job.
 */
public class GitHubClient {

    private final RestClient rest;
    private final String baseUrl;

    public GitHubClient(RestClient.Builder builder, GitHubProperties props) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(props.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(props.timeout());
        builder.baseUrl(props.baseUrl())
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, "codeeval-repo-fetcher");
        if (props.hasToken()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.token());
        }
        this.rest = builder.build();
        this.baseUrl = props.baseUrl();
    }

    /** Uses an already configured client (tests bind a mock server to it). */
    public GitHubClient(RestClient rest) {
        this.rest = rest;
        this.baseUrl = "";
    }

    public JsonNode repository(String owner, String repo) {
        return call(owner + "/" + repo, () -> rest.get().uri("/repos/{o}/{r}", owner, repo).retrieve().body(JsonNode.class));
    }

    public JsonNode languages(String owner, String repo) {
        return call(owner + "/" + repo, () -> rest.get().uri("/repos/{o}/{r}/languages", owner, repo).retrieve().body(JsonNode.class));
    }

    public JsonNode tree(String owner, String repo, String branch) {
        return call(owner + "/" + repo, () -> rest.get().uri("/repos/{o}/{r}/git/trees/{b}?recursive=1", owner, repo, branch)
                .retrieve().body(JsonNode.class));
    }

    public JsonNode commits(String owner, String repo, int count) {
        return call(owner + "/" + repo, () -> rest.get().uri("/repos/{o}/{r}/commits?per_page={n}", owner, repo, count)
                .retrieve().body(JsonNode.class));
    }

    /** The README as plain text, or empty when the repository has none. */
    public Optional<String> readme(String owner, String repo) {
        try {
            return Optional.ofNullable(call(owner + "/" + repo, () -> rest.get().uri("/repos/{o}/{r}/readme", owner, repo)
                    .header(HttpHeaders.ACCEPT, "application/vnd.github.raw+json").retrieve().body(String.class), null));
        } catch (RepositoryNotFoundException noReadme) {
            return Optional.empty();
        }
    }

    /** Remaining API quota. This call does not count against the limit. */
    public JsonNode rateLimit() {
        return call("rate_limit", () -> rest.get().uri("/rate_limit").retrieve().body(JsonNode.class));
    }

    public String baseUrl() {
        return baseUrl;
    }

    private JsonNode call(String what, Supplier<JsonNode> request) {
        return call(what, request, MissingNode.getInstance());
    }

    /**
     * Runs one request and translates GitHub's error codes. {@code whenEmpty} is returned for
     * 409 Conflict, which GitHub sends for an empty repository (no commits, no tree).
     */
    private <T> T call(String what, Supplier<T> request, T whenEmpty) {
        try {
            return request.get();
        } catch (HttpClientErrorException e) {
            HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
            if (status == HttpStatus.NOT_FOUND) {
                throw new RepositoryNotFoundException(what);
            }
            if (status == HttpStatus.CONFLICT) {
                return whenEmpty;
            }
            if (status == HttpStatus.FORBIDDEN || status == HttpStatus.TOO_MANY_REQUESTS) {
                throw new GitHubUnavailableException("GitHub API rate limit reached; set GITHUB_TOKEN for a higher limit", true, e);
            }
            throw new GitHubUnavailableException("GitHub rejected the request: " + e.getStatusCode(), false, e);
        } catch (HttpServerErrorException e) {
            throw new GitHubUnavailableException("GitHub returned " + e.getStatusCode(), false, e);
        } catch (ResourceAccessException e) {
            throw new GitHubUnavailableException("Cannot reach GitHub: " + e.getMessage(), false, e);
        }
    }
}
