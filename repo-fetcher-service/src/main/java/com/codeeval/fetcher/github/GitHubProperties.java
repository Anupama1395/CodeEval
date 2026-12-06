package com.codeeval.fetcher.github;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Settings under {@code codeeval.github.*}. The token is optional and only read from the environment. */
@ConfigurationProperties("codeeval.github")
public record GitHubProperties(String baseUrl, String token, Duration timeout, int maxPaths, int maxReadmeChars,
                               int commitSample, Duration cacheTtl, int cacheMaxEntries, int retryAttempts,
                               Duration retryBackoff) {

    public GitHubProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.github.com" : baseUrl;
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
        maxPaths = maxPaths > 0 ? maxPaths : 3000;
        maxReadmeChars = maxReadmeChars > 0 ? maxReadmeChars : 20_000;
        commitSample = commitSample > 0 ? commitSample : 30;
        cacheTtl = cacheTtl == null ? Duration.ofMinutes(10) : cacheTtl;
        cacheMaxEntries = cacheMaxEntries > 0 ? cacheMaxEntries : 200;
        retryAttempts = retryAttempts > 0 ? retryAttempts : 3;
        retryBackoff = retryBackoff == null ? Duration.ofSeconds(1) : retryBackoff;
    }

    public boolean hasToken() {
        return token != null && !token.isBlank();
    }

    public static GitHubProperties defaults(String baseUrl) {
        return new GitHubProperties(baseUrl, null, null, 0, 0, 0, null, 0, 0, Duration.ofMillis(10));
    }
}
