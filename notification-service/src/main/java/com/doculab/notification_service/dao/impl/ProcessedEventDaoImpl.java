package com.doculab.notification_service.dao.impl;

import com.doculab.notification_service.dao.ProcessedEventDao;
import com.doculab.notification_service.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ProcessedEventDaoImpl implements ProcessedEventDao {

    private final ProcessedEventRepository repository;

    @Override
    public boolean markProcessed(UUID eventId, String topic, Instant at) {
        return repository.insertIfAbsent(eventId, topic, at) == 1;
    }

    @Override
    public int purgeBefore(Instant before) {
        return repository.deleteProcessedBefore(before);
    }
}
