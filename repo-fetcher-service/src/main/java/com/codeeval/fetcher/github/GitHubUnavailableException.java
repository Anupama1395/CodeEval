package com.codeeval.fetcher.github;

/** A temporary problem (rate limit, 5xx, network). The call may succeed if repeated later. */
public class GitHubUnavailableException extends RuntimeException {

    private final boolean rateLimited;

    public GitHubUnavailableException(String message, boolean rateLimited, Throwable cause) {
        super(message, cause);
        this.rateLimited = rateLimited;
    }

    public boolean isRateLimited() {
        return rateLimited;
    }
}
