package com.codeeval.notification.channel;

import com.codeeval.notification.channel.format.PlainTextFormat;
import com.codeeval.notification.channel.sender.MessageSender;
import com.codeeval.notification.persistence.Subscription;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the channel tree for one notification: a {@link CompositeChannel} holding the log
 * channel plus one {@link WebhookChannel} per matching subscription. Every webhook uses the
 * same (retrying) sender, and its own format.
 */
public class ChannelFactory {

    private final MessageSender sender;
    private final LogChannel logChannel = new LogChannel(new PlainTextFormat());

    public ChannelFactory(MessageSender sender) {
        this.sender = sender;
    }

    public WebhookChannel webhook(Subscription subscription) {
        return new WebhookChannel(URI.create(subscription.getTargetUrl()), subscription.getFormat().format(), sender);
    }

    public CompositeChannel forSubscriptions(List<Subscription> subscriptions) {
        List<NotificationChannel> channels = new ArrayList<>();
        channels.add(logChannel);
        subscriptions.forEach(s -> channels.add(webhook(s)));
        return new CompositeChannel(channels);
    }
}
