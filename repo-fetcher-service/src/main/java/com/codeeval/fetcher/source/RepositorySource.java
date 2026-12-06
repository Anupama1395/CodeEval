package com.codeeval.fetcher.source;

import com.codeeval.events.RepositorySnapshot;

/** Target interface: "give me a snapshot of this repository". Implemented by the adapter and the proxy. */
public interface RepositorySource {

    RepositorySnapshot fetch(RepositoryCoordinates repository);

    /** True if the next {@link #fetch} will be answered without calling GitHub. */
    default boolean isCached(RepositoryCoordinates repository) {
        return false;
    }
}
