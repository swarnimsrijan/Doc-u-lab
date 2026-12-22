package com.doculab.notification_service.consumer;

import com.doculab.notification_service.service.EventIngestService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka entry point. Thin on purpose: everything else is in {@link EventIngestService}. */
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    public static final String LISTENER_ID = "notification-events";

    private final EventIngestService ingest;

    @KafkaListener(id = LISTENER_ID, topics = "#{T(com.doculab.notification_service.config.KafkaConsumerConfig).TOPICS}",
            autoStartup = "${doculab.notifications.events-enabled:false}")
    public void onEvent(ConsumerRecord<String, String> record) {
        ingest.ingest(record.topic(), record.value());
    }
}
