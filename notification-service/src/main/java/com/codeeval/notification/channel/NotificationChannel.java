package com.codeeval.notification.channel;

import com.codeeval.notification.domain.Notification;

import java.util.List;

/**
 * Somewhere a notification can be delivered. A single channel (the log, one webhook) and a group
 * of channels ({@link CompositeChannel}) share this interface, so the dispatcher never needs to
 * know how many destinations there are.
 */
public interface NotificationChannel {

    /** Short type name shown in the delivery history, e.g. "webhook". */
    String name();

    /** Where it goes, e.g. the webhook URL. */
    String target();

    /** Delivers and reports the outcome. Must not throw for an ordinary delivery failure. */
    List<Delivery> deliver(Notification notification);
}
