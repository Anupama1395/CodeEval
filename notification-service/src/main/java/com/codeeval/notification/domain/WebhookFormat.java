package com.codeeval.notification.domain;

import com.codeeval.notification.channel.format.DiscordFormat;
import com.codeeval.notification.channel.format.JsonFormat;
import com.codeeval.notification.channel.format.MessageFormat;
import com.codeeval.notification.channel.format.SlackFormat;

/** The payload shapes a webhook subscription can ask for. */
public enum WebhookFormat {
    SLACK(new SlackFormat()),
    DISCORD(new DiscordFormat()),
    JSON(new JsonFormat());

    private final MessageFormat format;

    WebhookFormat(MessageFormat format) {
        this.format = format;
    }

    public MessageFormat format() {
        return format;
    }
}
