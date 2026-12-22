package com.doculab.events.config;

import com.doculab.events.EventPublisher;
import com.doculab.events.outbox.JdbcOutboxStore;
import com.doculab.events.outbox.OutboxEventPublisher;
import com.doculab.events.outbox.OutboxRelay;
import com.doculab.events.outbox.OutboxStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaConnectionDetails;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.ProducerListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/**
 * Wires the outbox into any service that has a JDBC {@code DataSource}:
 * an {@link EventPublisher} always, and the Kafka relay plus topic creation when
 * {@code doculab.events.enabled=true}.
 */
@AutoConfiguration(after = {JdbcTemplateAutoConfiguration.class, JacksonAutoConfiguration.class,
        KafkaAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnClass(JdbcTemplate.class)
@ConditionalOnBean(JdbcTemplate.class)
@EnableConfigurationProperties(EventsProperties.class)
public class EventsAutoConfiguration {

    /** Envelopes always carry ISO-8601 timestamps, whatever the service's own Jackson settings. */
    static ObjectMapper eventMapper(ObjectProvider<ObjectMapper> appMapper) {
        ObjectMapper base = appMapper.getIfAvailable(ObjectMapper::new).copy();
        return base.registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxStore outboxStore(JdbcTemplate jdbc) {
        return new JdbcOutboxStore(jdbc);
    }

    @Bean
    @ConditionalOnMissingBean
    EventPublisher eventPublisher(OutboxStore store, ObjectProvider<ObjectMapper> mapper, ObjectProvider<Clock> clock) {
        return new OutboxEventPublisher(store, eventMapper(mapper), clock.getIfAvailable(Clock::systemUTC));
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "doculab.events", name = "enabled", havingValue = "true")
    static class RelayConfiguration {

        @Bean
        KafkaAdmin.NewTopics doculabOwnedTopics(EventsProperties props) {
            return new KafkaAdmin.NewTopics(props.ownedTopics().stream()
                    .map(name -> TopicBuilder.name(name).partitions(props.partitions()).replicas(props.replicas()).build())
                    .toArray(NewTopic[]::new));
        }

        @Bean
        OutboxRelayRunner outboxRelayRunner(EventsProperties props, OutboxStore store, KafkaProperties kafka,
                                            ObjectProvider<KafkaConnectionDetails> connection,
                                            ObjectProvider<SslBundles> ssl, PlatformTransactionManager txManager,
                                            ObjectProvider<Clock> clock, ObjectProvider<MeterRegistry> meters) {
            DefaultKafkaProducerFactory<String, String> producers = new DefaultKafkaProducerFactory<>(
                    producerConfig(kafka, connection.getIfAvailable(), ssl.getIfAvailable(), props), new StringSerializer(), new StringSerializer());
            KafkaTemplate<String, String> template = new KafkaTemplate<>(producers);
            // The default listener logs the payload on failure; the relay logs failures without it.
            template.setProducerListener(new ProducerListener<>() {
            });
            OutboxRelay relay = OutboxRelay.builder()
                    .store(store)
                    .kafka(template)
                    .transactions(new TransactionTemplate(txManager))
                    .clock(clock.getIfAvailable(Clock::systemUTC))
                    .batchSize(props.batchSize())
                    .sendTimeout(props.sendTimeout())
                    .maxBackoff(props.maxBackoff())
                    .retention(props.retention())
                    .listener(metrics(meters.getIfAvailable(), store))
                    .build();
            return new OutboxRelayRunner(relay, props.pollInterval(), producers);
        }

        /**
         * The service's spring.kafka.* settings (SASL etc.) with the broker address from
         * {@link KafkaConnectionDetails} (properties or a service connection), made safe for an
         * outbox producer.
         */
        static Map<String, Object> producerConfig(KafkaProperties kafka, KafkaConnectionDetails connection,
                                                  SslBundles ssl, EventsProperties props) {
            Map<String, Object> config = new HashMap<>(kafka.buildProducerProperties(ssl));
            if (connection != null) {
                config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, connection.getProducer().getBootstrapServers());
                if (connection.getProducer().getSecurityProtocol() != null) {
                    config.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, connection.getProducer().getSecurityProtocol());
                }
            }
            config.put(ProducerConfig.ACKS_CONFIG, "all");
            config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
            // Fail fast instead of blocking the relay for the 60 s default when Kafka is down.
            int timeout = (int) props.sendTimeout().toMillis();
            config.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, timeout);
            config.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, Math.max(1000, timeout / 2));
            config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, timeout);
            config.put(ProducerConfig.LINGER_MS_CONFIG, 0);
            return config;
        }

        static OutboxRelay.Listener metrics(MeterRegistry registry, OutboxStore store) {
            if (registry == null) {
                return OutboxRelay.Listener.NONE;
            }
            Gauge.builder("doculab.events.outbox.pending", store, OutboxStore::countPending)
                    .description("Events waiting to be published").register(registry);
            return new OutboxRelay.Listener() {
                @Override
                public void published(String topic) {
                    Counter.builder("doculab.events.published").tag("topic", topic).register(registry).increment();
                }

                @Override
                public void failed(String topic) {
                    Counter.builder("doculab.events.publish.failures").tag("topic", topic).register(registry).increment();
                }
            };
        }
    }
}
