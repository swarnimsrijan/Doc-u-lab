package com.doculab.events.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * {@code doculab.events.*}. With {@code enabled=false} (the default) events are still written to
 * the outbox, but nothing talks to Kafka: the service runs without a broker, and the backlog is
 * published once events are turned on.
 *
 * @param enabled      publish the outbox to Kafka and create {@code ownedTopics}
 * @param ownedTopics  topics this service produces; created on start-up if missing
 * @param partitions   partitions for created topics
 * @param replicas     replication factor for created topics
 * @param batchSize    events per polling round
 * @param pollInterval delay between rounds
 * @param sendTimeout  how long to wait for Kafka to acknowledge one event
 * @param maxBackoff   longest pause after repeated failures
 * @param retention    how long published events stay in the table
 */
@ConfigurationProperties(prefix = "doculab.events")
public record EventsProperties(
        boolean enabled,
        List<String> ownedTopics,
        Integer partitions,
        Short replicas,
        Integer batchSize,
        Duration pollInterval,
        Duration sendTimeout,
        Duration maxBackoff,
        Duration retention) {

    public EventsProperties {
        ownedTopics = ownedTopics == null ? List.of() : List.copyOf(ownedTopics);
        partitions = partitions == null ? 3 : partitions;
        replicas = replicas == null ? 1 : replicas;
        batchSize = batchSize == null ? 100 : batchSize;
        pollInterval = pollInterval == null ? Duration.ofSeconds(1) : pollInterval;
        sendTimeout = sendTimeout == null ? Duration.ofSeconds(10) : sendTimeout;
        maxBackoff = maxBackoff == null ? Duration.ofMinutes(1) : maxBackoff;
        retention = retention == null ? Duration.ofDays(7) : retention;
    }
}
