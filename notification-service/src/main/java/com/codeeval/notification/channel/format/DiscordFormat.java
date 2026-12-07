package com.codeeval.notification.channel.format;

import com.codeeval.events.EventMapper;
import com.codeeval.notification.domain.Notification;

import java.util.Map;

/** Discord webhook payload: {@code {"content": "..."}} with Markdown. */
public final class DiscordFormat implements MessageFormat {

    @Override
    public String name() {
        return "discord";
    }

    @Override
    public String render(Notification n) {
        String content = "**" + MessageFormat.headline(n) + "**\n" + n.message() + "\n" + n.link();
        return EventMapper.INSTANCE.write(Map.of("content", content));
    }
}
