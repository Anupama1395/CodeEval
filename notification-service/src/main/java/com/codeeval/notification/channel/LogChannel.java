package com.codeeval.notification.channel;

import com.codeeval.notification.channel.format.MessageFormat;
import com.codeeval.notification.domain.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Writes every notification to the service log. Always part of the composite. */
public final class LogChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger("notifications");
    private final MessageFormat format;

    public LogChannel(MessageFormat format) {
        this.format = format;
    }

    @Override
    public String name() {
        return "log";
    }

    @Override
    public String target() {
        return "service log";
    }

    @Override
    public List<Delivery> deliver(Notification notification) {
        log.info(format.render(notification));
        return List.of(Delivery.sent(name(), target(), "logged"));
    }
}
