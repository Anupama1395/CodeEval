package com.codeeval.notification.channel.format;

import com.codeeval.notification.domain.Notification;

/** Implementor side of the Bridge: turns a notification into the text a destination expects. */
public interface MessageFormat {

    String name();

    String render(Notification notification);

    /** One line used by every format: "[COMPLETED] acme/app scored A (91.0/100)". */
    static String headline(Notification n) {
        return "[" + n.kind() + "] " + n.title();
    }
}
