package com.codeeval.notification.application;

import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;

/** Body of {@code POST /api/subscriptions}. Only {@code targetUrl} is required. */
public record SubscriptionRequest(String name, String repositoryFilter, String targetUrl, WebhookFormat format,
                                  NotifyOn notifyOn) {
}
