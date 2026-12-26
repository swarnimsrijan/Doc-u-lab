package com.doculab.audit_service.config;

import com.doculab.events.EventTypes;
import com.doculab.events.MalformedEventException;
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
 * parked on {@value #DEAD_LETTER_TOPIC}; a malformed one goes there at once. It has its own
 * dead-letter topic so it doesn't mix with notification-service's {@code <topic>.DLT}.
 */
@Configuration
public class KafkaConsumerConfig {

    public static final String DEAD_LETTER_TOPIC = "audit-service.DLT";

    /** Every topic in the contract (KafkaTopics.md): the trail records all of them. */
    public static final List<String> TOPICS = List.of(
            EventTypes.USER_REGISTERED, EventTypes.USER_UPDATED,
            EventTypes.USER_BLOCKED, EventTypes.USER_UNBLOCKED, EventTypes.USER_ROLE_UPDATED,
            EventTypes.DOCUMENT_CREATED, EventTypes.DOCUMENT_UPDATED, EventTypes.DOCUMENT_SHARED,
            EventTypes.DOCUMENT_ACCESS_REVOKED, EventTypes.DOCUMENT_DELETED,
            EventTypes.COMMENT_CREATED, EventTypes.COMMENT_REPLIED);

    /** Picked up by Boot's listener container factory. */
    @Bean
    public CommonErrorHandler eventErrorHandler(KafkaOperations<Object, Object> template, AuditProperties properties) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(DEAD_LETTER_TOPIC, -1));
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(properties.retryAttempts());
        backOff.setInitialInterval(properties.retryInitialInterval().toMillis());
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(properties.retryMaxInterval().toMillis());
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(MalformedEventException.class);
        return handler;
    }

    /** The broker doesn't auto-create topics, so this service creates its own dead-letter topic. */
    @Bean
    @ConditionalOnProperty(prefix = "doculab.audit", name = "events-enabled", havingValue = "true")
    public KafkaAdmin.NewTopics deadLetterTopic() {
        return new KafkaAdmin.NewTopics(TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(3).replicas(1).build());
    }
}
