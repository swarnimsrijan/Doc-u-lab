package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.config.NotificationProperties;
import com.doculab.notification_service.dao.ProcessedEventDao;
import com.doculab.notification_service.service.RetentionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Slf4j
@Service
@RequiredArgsConstructor
public class RetentionServiceImpl implements RetentionService {

    private final ProcessedEventDao processed;
    private final NotificationProperties properties;
    private final Clock clock;

    @Override
    @Transactional
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purgeProcessedEvents() {
        int removed = processed.purgeBefore(clock.instant().minus(properties.processedEventRetention()));
        if (removed > 0) {
            log.info("Purged {} processed event ids", removed);
        }
        return removed;
    }
}
