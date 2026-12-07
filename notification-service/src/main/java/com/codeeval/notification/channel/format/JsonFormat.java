package com.codeeval.notification.channel.format;

import com.codeeval.events.EventMapper;
import com.codeeval.notification.domain.Notification;

/** The whole notification as JSON, for custom integrations. */
public final class JsonFormat implements MessageFormat {

    @Override
    public String name() {
        return "json";
    }

    @Override
    public String render(Notification n) {
        return EventMapper.INSTANCE.write(n);
    }
}
