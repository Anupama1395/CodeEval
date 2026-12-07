package com.codeeval.notification.channel.sender;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Duration;

/**
 * Design pattern: Decorator.
 *
 * Wraps any {@link MessageSender} and adds retries with a growing pause, without the wrapped
 * sender knowing. Only retryable failures (network, 5xx, 429) are retried; a 404 fails at once.
 * Retrying here, per destination, means a failing webhook never makes Kafka redeliver the event,
 * so the destinations that already succeeded are not notified twice.
 */
public final class RetryingSender implements MessageSender {

    /** Pauses between attempts; tests pass one that does not really sleep. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(RetryingSender.class);
    private final MessageSender delegate;
    private final int attempts;
    private final Duration backoff;
    private final Sleeper sleeper;

    public RetryingSender(MessageSender delegate, int attempts, Duration backoff, Sleeper sleeper) {
        if (attempts < 1) throw new IllegalArgumentException("attempts must be at least 1");
        this.delegate = delegate;
        this.attempts = attempts;
        this.backoff = backoff;
        this.sleeper = sleeper;
    }

    @Override
    public String send(URI target, String jsonBody) {
        for (int attempt = 1; ; attempt++) {
            try {
                String result = delegate.send(target, jsonBody);
                return attempt == 1 ? result : result + " after " + attempt + " attempts";
            } catch (DeliveryException e) {
                if (!e.isRetryable() || attempt >= attempts) {
                    throw attempt == 1 ? e
                            : new DeliveryException(e.getMessage() + " (gave up after " + attempt + " attempts)", false);
                }
                log.info("Delivery to {} failed (attempt {}/{}): {}", target, attempt, attempts, e.getMessage());
                pause(backoff.multipliedBy(attempt));
            }
        }
    }

    private void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeliveryException("Interrupted while waiting to retry", false);
        }
    }
}
