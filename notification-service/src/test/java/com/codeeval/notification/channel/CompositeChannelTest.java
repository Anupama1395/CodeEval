package com.codeeval.notification.channel;

import com.codeeval.notification.domain.Notification;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.codeeval.notification.support.Samples.notification;
import static org.assertj.core.api.Assertions.assertThat;

/** Composite pattern: a group of channels is used exactly like one channel. */
class CompositeChannelTest {

    private static NotificationChannel channel(String name, boolean explode) {
        return new NotificationChannel() {
            public String name() { return name; }
            public String target() { return name + "-target"; }
            public List<Delivery> deliver(Notification n) {
                if (explode) throw new IllegalStateException("boom");
                return List.of(Delivery.sent(name, target(), "ok"));
            }
        };
    }

    @Test
    void deliversToEveryChildAndIsolatesAFailingOne() {
        CompositeChannel composite = new CompositeChannel(List.of(channel("a", false), channel("b", true), channel("c", false)));

        List<Delivery> deliveries = composite.deliver(notification("acme/app", Notification.Kind.COMPLETED, "A"));

        assertThat(deliveries).extracting(Delivery::channel).containsExactly("a", "b", "c");
        assertThat(deliveries).extracting(Delivery::status)
                .containsExactly(Delivery.Status.SENT, Delivery.Status.FAILED, Delivery.Status.SENT);
        assertThat(deliveries.get(1).detail()).contains("boom");
    }

    @Test
    void compositesNest() {
        CompositeChannel inner = new CompositeChannel(List.of(channel("x", false), channel("y", false)));
        CompositeChannel outer = new CompositeChannel(List.of(inner, channel("z", false)));

        assertThat(outer.deliver(notification("a/b", Notification.Kind.FAILED, null))).hasSize(3);
    }
}
