package com.doculab.collaboration_service.scheduler;

import com.doculab.collaboration_service.config.CollabProperties;
import com.doculab.collaboration_service.room.RoomRegistry;
import com.doculab.collaboration_service.service.RoomPersistenceService;
import com.doculab.collaboration_service.service.RoomStoreUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/** Purges stored lineages that are fully saved and unused for {@code stored-room-ttl}. */
@Component
public class StoredRoomRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(StoredRoomRetentionJob.class);

    private final RoomPersistenceService persistence;
    private final RoomRegistry rooms;
    private final Duration ttl;
    private final Clock clock = Clock.systemUTC();

    public StoredRoomRetentionJob(RoomPersistenceService persistence, RoomRegistry rooms, CollabProperties properties) {
        this.persistence = persistence;
        this.rooms = rooms;
        this.ttl = properties.collab().storedRoomTtl();
    }

    @Scheduled(initialDelayString = "${doculab.collab.stored-room-purge-interval:PT1H}",
            fixedDelayString = "${doculab.collab.stored-room-purge-interval:PT1H}")
    public void purge() {
        try {
            int purged = persistence.purgeStale(clock.instant().minus(ttl), rooms.documentIds());
            if (purged > 0) {
                log.info("Purged {} stored co-editing rooms unused for {}", purged, ttl);
            }
        } catch (RoomStoreUnavailableException e) {
            log.warn("Stored room purge skipped: {}", e.getMessage());
        }
    }
}
