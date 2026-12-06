package com.codeeval.fetcher.command;

import com.codeeval.fetcher.github.GitHubUnavailableException;
import com.codeeval.fetcher.github.RepositoryNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetryingCommandExecutorTest {

    private final List<Duration> waits = new ArrayList<>();
    private final RetryingCommandExecutor executor = new RetryingCommandExecutor(3, Duration.ofSeconds(1), waits::add);

    private Command<String> failing(int failures, RuntimeException error) {
        AtomicInteger calls = new AtomicInteger();
        return new Command<>() {
            public String execute() {
                if (calls.incrementAndGet() <= failures) throw error;
                return "ok after " + calls.get();
            }
            public String description() { return "test"; }
        };
    }

    @Test
    void repeatsATemporaryFailureWithGrowingPauses() {
        String result = executor.execute(failing(2, new GitHubUnavailableException("503", false, null)));

        assertThat(result).isEqualTo("ok after 3");
        assertThat(waits).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void givesUpAfterTheLastAttempt() {
        assertThatThrownBy(() -> executor.execute(failing(5, new GitHubUnavailableException("503", false, null))))
                .isInstanceOf(GitHubUnavailableException.class);
        assertThat(waits).hasSize(2);
    }

    @Test
    void doesNotRepeatPermanentErrorsOrRateLimits() {
        assertThatThrownBy(() -> executor.execute(failing(1, new RepositoryNotFoundException("a/b"))))
                .isInstanceOf(RepositoryNotFoundException.class);
        assertThatThrownBy(() -> executor.execute(failing(1, new GitHubUnavailableException("limit", true, null))))
                .isInstanceOf(GitHubUnavailableException.class);
        assertThat(waits).isEmpty();
    }
}
