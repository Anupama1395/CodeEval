package com.codeeval.notification.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * A built-in webhook receiver for demos: subscribe {@code http://localhost:8093/api/demo-webhook}
 * and see exactly what a Slack or Discord server would receive, without an account there.
 * It keeps the last 20 payloads in memory.
 */
@RestController
@RequestMapping("/api/demo-webhook")
public class DemoWebhookController {

    public record ReceivedPayload(String receivedAt, String body) {
    }

    private static final int KEEP = 20;
    private final Deque<ReceivedPayload> received = new ArrayDeque<>();
    private final Clock clock;

    public DemoWebhookController(Clock clock) {
        this.clock = clock;
    }

    @PostMapping
    public synchronized ResponseEntity<Void> receive(@RequestBody String body) {
        received.addFirst(new ReceivedPayload(clock.instant().toString(), body));
        while (received.size() > KEEP) received.removeLast();
        return ResponseEntity.ok().build();
    }

    @GetMapping
    public synchronized List<ReceivedPayload> list() {
        return List.copyOf(received);
    }

    @DeleteMapping
    public synchronized ResponseEntity<Void> clear() {
        received.clear();
        return ResponseEntity.noContent().build();
    }
}
