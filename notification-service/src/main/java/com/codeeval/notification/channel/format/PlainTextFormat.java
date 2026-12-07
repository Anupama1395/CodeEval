package com.codeeval.notification.channel.format;

import com.codeeval.notification.domain.Notification;

/** One readable line, used by the log channel. */
public final class PlainTextFormat implements MessageFormat {

    @Override
    public String name() {
        return "text";
    }

    @Override
    public String render(Notification n) {
        return MessageFormat.headline(n) + " | " + n.message() + " | " + n.link();
    }
}
