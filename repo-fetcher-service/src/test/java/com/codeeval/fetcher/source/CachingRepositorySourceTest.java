package com.codeeval.fetcher.source;

import com.codeeval.events.RepositorySnapshot;
import com.codeeval.fetcher.support.Snapshots;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CachingRepositorySourceTest {

    private final AtomicInteger realCalls = new AtomicInteger();
    private final RepositorySource real = repo -> {
        realCalls.incrementAndGet();
        return Snapshots.of(repo.owner(), repo.name());
    };
    private Instant now = Instant.parse("2026-12-06T10:00:00Z");
    private final Clock clock = new Clock() {
        public ZoneOffset getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId zone) { return this; }
        public Instant instant() { return now; }
    };

    @Test
    void secondRequestForTheSameRepositoryDoesNotCallGitHub() {
        var proxy = new CachingRepositorySource(real, Duration.ofMinutes(10), 10, clock);

        RepositorySnapshot first = proxy.fetch(new RepositoryCoordinates("acme", "shop"));
        assertThat(proxy.isCached(new RepositoryCoordinates("ACME", "Shop"))).isTrue();
        RepositorySnapshot second = proxy.fetch(new RepositoryCoordinates("ACME", "Shop"));

        assertThat(second).isSameAs(first);
        assertThat(realCalls).hasValue(1);
        assertThat(proxy.stats().hits()).isEqualTo(1);
        assertThat(proxy.stats().misses()).isEqualTo(1);
    }

    @Test
    void expiredEntriesAreFetchedAgain() {
        var proxy = new CachingRepositorySource(real, Duration.ofMinutes(10), 10, clock);
        proxy.fetch(new RepositoryCoordinates("acme", "shop"));

        now = now.plus(Duration.ofMinutes(11));
        proxy.fetch(new RepositoryCoordinates("acme", "shop"));

        assertThat(realCalls).hasValue(2);
    }

    @Test
    void neverHoldsMoreThanTheMaximumNumberOfEntries() {
        var proxy = new CachingRepositorySource(real, Duration.ofMinutes(10), 2, clock);
        for (String name : new String[]{"a", "b", "c"}) {
            now = now.plusSeconds(1);
            proxy.fetch(new RepositoryCoordinates("acme", name));
        }

        assertThat(proxy.stats().size()).isEqualTo(2);
        assertThat(proxy.isCached(new RepositoryCoordinates("acme", "a"))).isFalse();
    }
}
