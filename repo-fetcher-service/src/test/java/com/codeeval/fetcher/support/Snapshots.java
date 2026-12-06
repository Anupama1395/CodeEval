package com.codeeval.fetcher.support;

import com.codeeval.events.RepositorySnapshot;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Snapshots {
    private Snapshots() {
    }

    public static RepositorySnapshot of(String owner, String name) {
        Instant t = Instant.parse("2026-12-01T00:00:00Z");
        return new RepositorySnapshot(owner, name, owner + "/" + name, "", "", "main", "Java", Map.of(), 0, 0, 0,
                null, List.of(), false, t, t, List.of("README.md"), false, "# x", List.of());
    }
}
