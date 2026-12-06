package com.codeeval.events;

import java.time.Instant;

/** The repository data was collected from GitHub and is ready for analysis. */
public record RepositoryFetched(String eventId, String evaluationId, RepositorySnapshot snapshot,
                                long fetchMillis, boolean fromCache, Instant occurredAt) implements IntegrationEvent {

    public static RepositoryFetched of(String evaluationId, RepositorySnapshot snapshot, long fetchMillis,
                                       boolean fromCache, Instant now) {
        return new RepositoryFetched(IntegrationEvent.idFor(evaluationId, "fetched"), evaluationId, snapshot,
                fetchMillis, fromCache, now);
    }
}
