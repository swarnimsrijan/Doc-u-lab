package com.doculab.collaboration_service.room;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * In-memory rooms, one per document being edited. Single instance by design (see README). Rooms
 * are also stored, so evicting one here only frees memory; its next join restores it.
 */
@Component
public class RoomRegistry {

    private static final Logger log = LoggerFactory.getLogger(RoomRegistry.class);

    private final Map<UUID, Room> rooms = new ConcurrentHashMap<>();

    public RoomRegistry(MeterRegistry meters) {
        Gauge.builder("collab.rooms", rooms, Map::size).description("documents with a live room").register(meters);
        Gauge.builder("collab.connections", this, r -> r.rooms.values().stream().mapToInt(room -> {
            synchronized (room) {
                return room.memberCount();
            }
        }).sum()).description("open co-editing connections").register(meters);
    }

    /** The existing room, or a new one seeded by {@code create} (called at most once per document). */
    public Room getOrCreate(UUID documentId, Supplier<Room> create) {
        return rooms.computeIfAbsent(documentId, id -> create.get());
    }

    public Room get(UUID documentId) {
        return rooms.get(documentId);
    }

    public Collection<Room> all() {
        return List.copyOf(rooms.values());
    }

    /** Documents that currently have a room in memory. */
    public Set<UUID> documentIds() {
        return Set.copyOf(rooms.keySet());
    }

    /** Drops rooms that have been empty for longer than {@code ttl} (their stored copy stays). */
    public void evictIdle(Instant now, Duration ttl) {
        for (Room room : all()) {
            synchronized (room) {
                Instant emptySince = room.emptySince();
                if (emptySince != null && emptySince.plus(ttl).isBefore(now)) {
                    if (room.hasUnsavedUpdates()) {
                        log.info("Unloading idle room for document {}; updates {}..{} stay stored until the next save",
                                room.documentId(), room.savedSeq() + 1, room.seq());
                    }
                    rooms.remove(room.documentId(), room);
                }
            }
        }
    }

    /** Removes a room immediately (e.g. the document was deleted). */
    public void remove(Room room) {
        rooms.remove(room.documentId(), room);
    }
}
