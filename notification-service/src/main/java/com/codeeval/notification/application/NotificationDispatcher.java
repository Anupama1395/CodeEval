package com.codeeval.notification.application;

import com.codeeval.notification.channel.ChannelFactory;
import com.codeeval.notification.channel.Delivery;
import com.codeeval.notification.channel.NotificationChannel;
import com.codeeval.notification.domain.Notification;
import com.codeeval.notification.persistence.NotificationRecord;
import com.codeeval.notification.persistence.NotificationRecordRepository;
import com.codeeval.notification.persistence.Subscription;
import com.codeeval.notification.persistence.SubscriptionRepository;

import java.time.Clock;
import java.util.List;

/**
 * Sends one notification: picks the subscriptions whose rule it satisfies, delivers through the
 * composite channel and stores the outcome of every delivery.
 */
public class NotificationDispatcher {

    private final SubscriptionRepository subscriptions;
    private final NotificationRecordRepository history;
    private final ChannelFactory channels;
    private final Clock clock;

    public NotificationDispatcher(SubscriptionRepository subscriptions, NotificationRecordRepository history,
                                  ChannelFactory channels, Clock clock) {
        this.subscriptions = subscriptions;
        this.history = history;
        this.channels = channels;
        this.clock = clock;
    }

    public NotificationRecord dispatch(Notification notification) {
        List<Subscription> matching = subscriptions.findAllByOrderByIdAsc().stream()
                .filter(s -> s.rule().isSatisfiedBy(notification))
                .toList();
        NotificationChannel channel = channels.forSubscriptions(matching);
        List<Delivery> deliveries = channel.deliver(notification);
        return history.save(NotificationRecord.of(notification, deliveries, clock.instant()));
    }
}
