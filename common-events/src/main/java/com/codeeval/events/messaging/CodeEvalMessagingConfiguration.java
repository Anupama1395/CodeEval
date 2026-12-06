package com.codeeval.events.messaging;

import com.codeeval.events.EventSerializationException;
import com.codeeval.events.Topics;
import com.codeeval.events.consumer.JdbcProcessedEventStore;
import com.codeeval.events.consumer.ProcessedEventStore;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Messaging setup shared by all services (imported with {@code @Import}):
 * topics, the event publisher, idempotency store and the retry + dead-letter error handler.
 */
@Configuration(proxyBeanMethods = false)
public class CodeEvalMessagingConfiguration {

    @Bean
    public KafkaAdmin.NewTopics codeEvalTopics(@Value("${codeeval.kafka.partitions:3}") int partitions) {
        List<NewTopic> topics = new ArrayList<>();
        for (String topic : Topics.all()) {
            topics.add(TopicBuilder.name(topic).partitions(partitions).replicas(1).build());
            topics.add(TopicBuilder.name(Topics.deadLetter(topic)).partitions(1).replicas(1).build());
        }
        return new KafkaAdmin.NewTopics(topics.toArray(NewTopic[]::new));
    }

    @Bean
    public EventPublisher eventPublisher(KafkaTemplate<String, String> template,
                                         @Value("${codeeval.kafka.publish-timeout:5s}") Duration timeout) {
        return new KafkaEventPublisher(template, timeout);
    }

    @Bean
    public ProcessedEventStore processedEventStore(JdbcTemplate jdbc, Clock clock) {
        return new JdbcProcessedEventStore(jdbc, clock);
    }

    /**
     * Retry a failing message twice, one second apart, then move it to {@code <topic>.DLT} so
     * one bad message cannot block its partition. Unreadable JSON goes to the DLT at once.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template,
                                                 @Value("${codeeval.kafka.retry-interval:1s}") Duration interval,
                                                 @Value("${codeeval.kafka.retry-attempts:2}") long attempts) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(Topics.deadLetter(record.topic()), -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(interval.toMillis(), attempts));
        handler.addNotRetryableExceptions(EventSerializationException.class);
        return handler;
    }
}
