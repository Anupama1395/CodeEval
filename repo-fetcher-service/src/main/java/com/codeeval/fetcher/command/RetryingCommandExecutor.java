package com.codeeval.fetcher.command;

import com.codeeval.fetcher.github.GitHubUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Invoker for {@link Command}s. Repeats a command when GitHub has a temporary problem, waiting a
 * little longer each time. Permanent errors (such as 404) are not repeated.
 */
public class RetryingCommandExecutor {

    /** Waiting is behind an interface so tests do not sleep. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(RetryingCommandExecutor.class);
    private final int maxAttempts;
    private final Duration backoff;
    private final Sleeper sleeper;

    public RetryingCommandExecutor(int maxAttempts, Duration backoff, Sleeper sleeper) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoff = backoff;
        this.sleeper = sleeper;
    }

    public <T> T execute(Command<T> command) {
        for (int attempt = 1; ; attempt++) {
            long start = System.nanoTime();
            try {
                T result = command.execute();
                log.info("{} succeeded on attempt {} in {} ms", command.description(), attempt,
                        (System.nanoTime() - start) / 1_000_000);
                return result;
            } catch (GitHubUnavailableException e) {
                if (attempt >= maxAttempts || e.isRateLimited()) {
                    // Waiting a second will not reset an hourly rate limit, so give up at once.
                    throw e;
                }
                log.warn("{} failed on attempt {} ({}); retrying", command.description(), attempt, e.getMessage());
                pause(backoff.multipliedBy(attempt));
            }
        }
    }

    private void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry", e);
        }
    }
}
