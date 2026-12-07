package com.codeeval.notification.channel;

import com.codeeval.notification.channel.format.MessageFormat;
import com.codeeval.notification.channel.sender.DeliveryException;
import com.codeeval.notification.channel.sender.MessageSender;
import com.codeeval.notification.domain.Notification;

import java.net.URI;
import java.util.List;

/**
 * Design pattern: Bridge.
 *
 * A channel (where and how a notification travels) holds a {@link MessageFormat} (what the
 * message looks like) and a {@link MessageSender} (the transport). The two hierarchies vary
 * independently: a new format (Teams, plain text) works with every channel and a new channel
 * works with every format, without one class per combination.
 */
public final class WebhookChannel implements NotificationChannel {

    private final URI url;
    private final MessageFormat format;
    private final MessageSender sender;

    public WebhookChannel(URI url, MessageFormat format, MessageSender sender) {
        this.url = url;
        this.format = format;
        this.sender = sender;
    }

    @Override
    public String name() {
        return "webhook/" + format.name();
    }

    @Override
    public String target() {
        return url.toString();
    }

    @Override
    public List<Delivery> deliver(Notification notification) {
        try {
            String detail = sender.send(url, format.render(notification));
            return List.of(Delivery.sent(name(), target(), detail));
        } catch (DeliveryException e) {
            return List.of(Delivery.failed(name(), target(), e.getMessage()));
        }
    }
}
