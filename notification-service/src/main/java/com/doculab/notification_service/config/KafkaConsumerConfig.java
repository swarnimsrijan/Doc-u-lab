package com.doculab.notification_service.config;

import com.doculab.events.EventTypes;
import com.doculab.events.MalformedEventException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

import java.util.List;

/**
 * Failure handling for the event listener: a message that fails is retried with backoff, then
 * sent to {@code <topic>.DLT}; one that can never succeed (malformed) goes there at once.
 */
@Configuration
public class KafkaConsumerConfig {

    /** Everything this service listens to (contract in KafkaTopics.md). */
    public static final List<String> TOPICS = List.of(
            EventTypes.USER_REGISTERED, EventTypes.USER_UPDATED,
            EventTypes.DOCUMENT_CREATED, EventTypes.DOCUMENT_UPDATED, EventTypes.DOCUMENT_SHARED,
            EventTypes.DOCUMENT_ACCESS_REVOKED, EventTypes.DOCUMENT_DELETED,
            EventTypes.COMMENT_CREATED, EventTypes.COMMENT_REPLIED);

    /** Picked up by Boot's listener container factory. */
    @Bean
    public CommonErrorHandler eventErrorHandler(KafkaOperations<Object, Object> template, NotificationProperties properties) {
        // Partition -1: let the producer choose, so the DLT doesn't need as many partitions as its source.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(record.topic() + EventTypes.DEAD_LETTER_SUFFIX, -1));
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(properties.retryAttempts());
        backOff.setInitialInterval(properties.retryInitialInterval().toMillis());
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(properties.retryMaxInterval().toMillis());
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(MalformedEventException.class);
        return handler;
    }

    /** The dead-letter topics are this service's to create (the broker doesn't auto-create topics). */
    @Bean
    @ConditionalOnProperty(prefix = "doculab.notifications", name = "events-enabled", havingValue = "true")
    public KafkaAdmin.NewTopics deadLetterTopics() {
        return new KafkaAdmin.NewTopics(TOPICS.stream()
                .map(t -> TopicBuilder.name(t + EventTypes.DEAD_LETTER_SUFFIX).partitions(3).replicas(1).build())
                .toArray(NewTopic[]::new));
    }
}
