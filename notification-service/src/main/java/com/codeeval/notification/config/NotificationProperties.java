package com.codeeval.notification.config;

import com.codeeval.notification.domain.WebhookFormat;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Settings under {@code codeeval.notification.*}. */
@ConfigurationProperties("codeeval.notification")
public record NotificationProperties(String uiUrl, Duration webhookTimeout, int retryAttempts, Duration retryBackoff,
                                     String defaultWebhookUrl, WebhookFormat defaultWebhookFormat) {

    public NotificationProperties {
        uiUrl = uiUrl == null || uiUrl.isBlank() ? "http://localhost:8090" : uiUrl;
        webhookTimeout = webhookTimeout == null ? Duration.ofSeconds(5) : webhookTimeout;
        retryAttempts = retryAttempts > 0 ? retryAttempts : 3;
        retryBackoff = retryBackoff == null ? Duration.ofMillis(500) : retryBackoff;
        defaultWebhookFormat = defaultWebhookFormat == null ? WebhookFormat.SLACK : defaultWebhookFormat;
    }

    public boolean hasDefaultWebhook() {
        return defaultWebhookUrl != null && !defaultWebhookUrl.isBlank();
    }
}
