package com.doculab.audit_service.consumer;

import com.doculab.audit_service.service.AuditIngestService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka entry point. Thin on purpose: everything else is in {@link AuditIngestService}. */
@Component
@RequiredArgsConstructor
public class AuditEventListener {

    public static final String LISTENER_ID = "audit-events";

    private final AuditIngestService ingest;

    @KafkaListener(id = LISTENER_ID, topics = "#{T(com.doculab.audit_service.config.KafkaConsumerConfig).TOPICS}",
            autoStartup = "${doculab.audit.events-enabled:false}")
    public void onEvent(ConsumerRecord<String, String> record) {
        ingest.ingest(record.topic(), record.value());
    }
}
