package com.doculab.events.config;

import com.doculab.events.outbox.OutboxRelay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;

/** Runs the relay on its own thread while the application is up, and closes the producer after. */
class OutboxRelayRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayRunner.class);

    private final OutboxRelay relay;
    private final Duration pollInterval;
    private final DefaultKafkaProducerFactory<String, String> producers;
    private ThreadPoolTaskScheduler scheduler;

    OutboxRelayRunner(OutboxRelay relay, Duration pollInterval, DefaultKafkaProducerFactory<String, String> producers) {
        this.relay = relay;
        this.pollInterval = pollInterval;
        this.producers = producers;
    }

    @Override
    public synchronized void start() {
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("outbox-relay-");
        scheduler.initialize();
        scheduler.scheduleWithFixedDelay(this::runOnce, pollInterval);
        log.info("Outbox relay started (every {})", pollInterval);
    }

    private void runOnce() {
        try {
            relay.relayOnce();
        } catch (RuntimeException e) {
            // e.g. the database is briefly unavailable; the next round tries again.
            log.warn("Outbox relay round failed: {}", e.toString());
        }
    }

    @Override
    public synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdown();
            scheduler = null;
        }
        producers.destroy();
    }

    @Override
    public synchronized boolean isRunning() {
        return scheduler != null;
    }
}
