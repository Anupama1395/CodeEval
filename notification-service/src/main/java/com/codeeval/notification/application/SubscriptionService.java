package com.codeeval.notification.application;

import com.codeeval.notification.channel.ChannelFactory;
import com.codeeval.notification.channel.Delivery;
import com.codeeval.notification.domain.NotificationFactory;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;
import com.codeeval.notification.persistence.Subscription;
import com.codeeval.notification.persistence.SubscriptionRepository;
import com.codeeval.notification.rules.NotificationRules;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Creates, lists, deletes and tests webhook subscriptions. */
public class SubscriptionService {

    private final SubscriptionRepository subscriptions;
    private final ChannelFactory channels;
    private final NotificationFactory notifications;
    private final Clock clock;

    public SubscriptionService(SubscriptionRepository subscriptions, ChannelFactory channels,
                               NotificationFactory notifications, Clock clock) {
        this.subscriptions = subscriptions;
        this.channels = channels;
        this.notifications = notifications;
        this.clock = clock;
    }

    public Subscription create(SubscriptionRequest request) {
        List<String> errors = new ArrayList<>();
        String url = request.targetUrl() == null ? "" : request.targetUrl().strip();
        validateUrl(url, errors);
        String filter = request.repositoryFilter() == null || request.repositoryFilter().isBlank()
                ? "*" : request.repositoryFilter().strip();
        if (!NotificationRules.REPOSITORY_FILTER.matcher(filter).matches()) {
            errors.add("repositoryFilter must be *, owner/* or owner/name");
        }
        String name = request.name() == null || request.name().isBlank() ? defaultName(url) : request.name().strip();
        if (name.length() > 80) errors.add("name must be at most 80 characters");
        if (!errors.isEmpty()) throw new InvalidSubscriptionException(errors);

        WebhookFormat format = request.format() == null ? WebhookFormat.JSON : request.format();
        NotifyOn notifyOn = request.notifyOn() == null ? NotifyOn.ALL : request.notifyOn();
        return subscriptions.save(new Subscription(name, filter, url, format, notifyOn, clock.instant()));
    }

    public List<Subscription> list() {
        return subscriptions.findAllByOrderByIdAsc();
    }

    public void delete(Long id) {
        if (!subscriptions.existsById(id)) throw new SubscriptionNotFoundException(id);
        subscriptions.deleteById(id);
    }

    /** Sends a sample notification to one subscription only, so a user can check the URL works. */
    public Delivery test(Long id) {
        Subscription subscription = subscriptions.findById(id).orElseThrow(() -> new SubscriptionNotFoundException(id));
        return channels.webhook(subscription).deliver(notifications.test(subscription.getName(), clock.instant())).get(0);
    }

    private static void validateUrl(String url, List<String> errors) {
        if (url.isEmpty()) {
            errors.add("targetUrl is required");
            return;
        }
        if (url.length() > 500) {
            errors.add("targetUrl must be at most 500 characters");
            return;
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) errors.add("targetUrl must start with http:// or https://");
            else if (uri.getHost() == null) errors.add("targetUrl must include a host name");
        } catch (URISyntaxException e) {
            errors.add("targetUrl is not a valid URL");
        }
    }

    private static String defaultName(String url) {
        try {
            String host = new URI(url).getHost();
            return host == null ? "Webhook" : "Webhook to " + host;
        } catch (URISyntaxException e) {
            return "Webhook";
        }
    }
}
