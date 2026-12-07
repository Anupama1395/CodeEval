package com.codeeval.notification.config;

import com.codeeval.events.messaging.CodeEvalMessagingConfiguration;
import com.codeeval.notification.application.NotificationDispatcher;
import com.codeeval.notification.application.SubscriptionRequest;
import com.codeeval.notification.application.SubscriptionService;
import com.codeeval.notification.channel.ChannelFactory;
import com.codeeval.notification.channel.sender.HttpMessageSender;
import com.codeeval.notification.channel.sender.MessageSender;
import com.codeeval.notification.channel.sender.RetryingSender;
import com.codeeval.notification.domain.NotificationFactory;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.persistence.NotificationRecordRepository;
import com.codeeval.notification.persistence.SubscriptionRepository;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(NotificationProperties.class)
@Import(CodeEvalMessagingConfiguration.class)
public class NotificationConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** The real HTTP sender, decorated with retries. Callers only ever see a MessageSender. */
    @Bean
    MessageSender messageSender(NotificationProperties props) {
        return new RetryingSender(new HttpMessageSender(props.webhookTimeout()), props.retryAttempts(),
                props.retryBackoff(), d -> Thread.sleep(d));
    }

    @Bean
    ChannelFactory channelFactory(MessageSender sender) {
        return new ChannelFactory(sender);
    }

    @Bean
    NotificationFactory notificationFactory(NotificationProperties props) {
        return new NotificationFactory(props.uiUrl());
    }

    @Bean
    NotificationDispatcher notificationDispatcher(SubscriptionRepository subscriptions,
                                                  NotificationRecordRepository history, ChannelFactory channels,
                                                  Clock clock) {
        return new NotificationDispatcher(subscriptions, history, channels, clock);
    }

    @Bean
    SubscriptionService subscriptionService(SubscriptionRepository subscriptions, ChannelFactory channels,
                                            NotificationFactory notifications, Clock clock) {
        return new SubscriptionService(subscriptions, channels, notifications, clock);
    }

    /** NOTIFY_WEBHOOK_URL subscribes one webhook at startup (once), e.g. a Slack channel. */
    @Bean
    ApplicationRunner defaultSubscription(NotificationProperties props, SubscriptionRepository repository,
                                          SubscriptionService service) {
        return args -> {
            if (props.hasDefaultWebhook() && !repository.existsByTargetUrl(props.defaultWebhookUrl().strip())) {
                service.create(new SubscriptionRequest("Default (NOTIFY_WEBHOOK_URL)", "*",
                        props.defaultWebhookUrl(), props.defaultWebhookFormat(), NotifyOn.ALL));
                LoggerFactory.getLogger(NotificationConfiguration.class).info("Subscribed NOTIFY_WEBHOOK_URL");
            }
        };
    }
}
