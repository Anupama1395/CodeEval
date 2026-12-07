package com.codeeval.notification;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Notification service: listens to the outcome of every evaluation (completed or failed) and
 * tells the people who subscribed, through webhooks (Slack, Discord or any JSON endpoint).
 * It was added after the other three services and none of them changed: it is just one more
 * Kafka consumer group on topics that already existed.
 */
@SpringBootApplication
public class NotificationServiceApplication {

    public static final String CONFIG_NAME = "notification";

    public static void main(String[] args) {
        new SpringApplicationBuilder(NotificationServiceApplication.class)
                .properties("spring.config.name=" + CONFIG_NAME)
                .run(args);
    }
}
