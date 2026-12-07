package com.codeeval.notification.channel.format;

import com.codeeval.events.EventMapper;
import com.codeeval.notification.domain.Notification;

import java.util.Map;

/** Slack incoming-webhook payload: {@code {"text": "..."}} with Slack's link syntax. */
public final class SlackFormat implements MessageFormat {

    @Override
    public String name() {
        return "slack";
    }

    @Override
    public String render(Notification n) {
        String text = "*" + MessageFormat.headline(n) + "*\n" + n.message() + "\n<" + n.link() + "|Open in CodeEval>";
        return EventMapper.INSTANCE.write(Map.of("text", text));
    }
}
