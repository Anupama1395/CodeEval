package com.codeeval.fetcher.source;

import com.codeeval.events.RepositorySnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Proxy: same interface as the real {@link RepositorySource}, but answers repeated requests for
 * the same repository from memory for a limited time. Unauthenticated GitHub allows only 60
 * requests an hour and one evaluation needs five, so this protects the quota.
 */
public class CachingRepositorySource implements RepositorySource {

    private static final Logger log = LoggerFactory.getLogger(CachingRepositorySource.class);

    private record Entry(RepositorySnapshot snapshot, Instant expiresAt) {
    }

    public record Stats(long hits, long misses, int size, long ttlSeconds) {
    }

    private final RepositorySource target;
    private final Duration ttl;
    private final int maxEntries;
    private final Clock clock;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public CachingRepositorySource(RepositorySource target, Duration ttl, int maxEntries, Clock clock) {
        this.target = target;
        this.ttl = ttl;
        this.maxEntries = maxEntries;
        this.clock = clock;
    }

    @Override
    public RepositorySnapshot fetch(RepositoryCoordinates repository) {
        Entry entry = cache.get(repository.cacheKey());
        if (entry != null && entry.expiresAt().isAfter(clock.instant())) {
            hits.incrementAndGet();
            log.info("Cache hit for {}", repository.fullName());
            return entry.snapshot();
        }
        misses.incrementAndGet();
        RepositorySnapshot snapshot = target.fetch(repository);
        cache.put(repository.cacheKey(), new Entry(snapshot, clock.instant().plus(ttl)));
        evictIfFull();
        return snapshot;
    }

    @Override
    public boolean isCached(RepositoryCoordinates repository) {
        Entry entry = cache.get(repository.cacheKey());
        return entry != null && entry.expiresAt().isAfter(clock.instant());
    }

    public Stats stats() {
        return new Stats(hits.get(), misses.get(), cache.size(), ttl.toSeconds());
    }

    private void evictIfFull() {
        Instant now = clock.instant();
        cache.values().removeIf(e -> !e.expiresAt().isAfter(now));
        while (cache.size() > maxEntries) {
            cache.entrySet().stream()
                    .min(Comparator.comparing(e -> e.getValue().expiresAt()))
                    .ifPresent(oldest -> cache.remove(oldest.getKey()));
        }
    }
}
