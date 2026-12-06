package com.codeeval.fetcher.source;

import java.util.Locale;

/** Identifies a GitHub repository. GitHub names are case-insensitive, so the cache key is lower case. */
public record RepositoryCoordinates(String owner, String name) {

    public String fullName() {
        return owner + "/" + name;
    }

    public String cacheKey() {
        return fullName().toLowerCase(Locale.ROOT);
    }
}
