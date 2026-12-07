package com.codeeval.notification.channel;

import com.codeeval.notification.domain.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Design pattern: Composite.
 *
 * A group of channels that is itself a channel. The dispatcher sends to "the channel" and does
 * not care whether that is one destination or ten. Each child is isolated: if one throws, the
 * failure is recorded and the others still receive the notification.
 */
public final class CompositeChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(CompositeChannel.class);
    private final List<NotificationChannel> children;

    public CompositeChannel(List<NotificationChannel> children) {
        this.children = List.copyOf(children);
    }

    @Override
    public String name() {
        return "composite";
    }

    @Override
    public String target() {
        return children.size() + " channels";
    }

    public List<NotificationChannel> children() {
        return children;
    }

    @Override
    public List<Delivery> deliver(Notification notification) {
        List<Delivery> results = new ArrayList<>();
        for (NotificationChannel child : children) {
            try {
                results.addAll(child.deliver(notification));
            } catch (RuntimeException e) {
                log.warn("Channel {} ({}) failed", child.name(), child.target(), e);
                results.add(Delivery.failed(child.name(), child.target(), "Unexpected error: " + e.getMessage()));
            }
        }
        return results;
    }
}
