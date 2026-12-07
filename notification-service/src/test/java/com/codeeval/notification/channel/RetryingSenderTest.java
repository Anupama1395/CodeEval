package com.codeeval.notification.channel;

import com.codeeval.notification.channel.sender.DeliveryException;
import com.codeeval.notification.channel.sender.MessageSender;
import com.codeeval.notification.channel.sender.RetryingSender;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Decorator pattern: retries are added around any sender without changing it. */
class RetryingSenderTest {

    private static final URI URL = URI.create("http://hooks.example/x");
    private final List<Duration> pauses = new ArrayList<>();

    private RetryingSender retrying(MessageSender inner) {
        return new RetryingSender(inner, 3, Duration.ofMillis(100), pauses::add);
    }

    @Test
    void retriesRetryableFailuresWithGrowingPausesThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        MessageSender flaky = (u, b) -> {
            if (calls.incrementAndGet() < 3) throw new DeliveryException("HTTP 503", true);
            return "HTTP 200";
        };

        assertThat(retrying(flaky).send(URL, "{}")).isEqualTo("HTTP 200 after 3 attempts");
        assertThat(pauses).containsExactly(Duration.ofMillis(100), Duration.ofMillis(200));
    }

    @Test
    void doesNotRetryAPermanentFailure() {
        AtomicInteger calls = new AtomicInteger();
        MessageSender notFound = (u, b) -> {
            calls.incrementAndGet();
            throw new DeliveryException("HTTP 404", false);
        };

        assertThatThrownBy(() -> retrying(notFound).send(URL, "{}")).hasMessage("HTTP 404");
        assertThat(calls).hasValue(1);
        assertThat(pauses).isEmpty();
    }

    @Test
    void givesUpAfterTheLastAttempt() {
        AtomicInteger calls = new AtomicInteger();
        MessageSender down = (u, b) -> {
            calls.incrementAndGet();
            throw new DeliveryException("HTTP 500", true);
        };

        assertThatThrownBy(() -> retrying(down).send(URL, "{}")).hasMessageContaining("gave up after 3 attempts");
        assertThat(calls).hasValue(3);
    }
}
