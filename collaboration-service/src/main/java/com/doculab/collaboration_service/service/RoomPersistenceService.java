package com.doculab.collaboration_service.service;

import com.doculab.collaboration_service.client.DocumentClient.DocumentState;
import com.doculab.collaboration_service.room.Room;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

/**
 * Keeps each document's co-editing lineage (roomId, base text, update log, save position) in
 * Postgres, so clients that reconnect after an idle eviction or a restart find the same room.
 *
 * <p>Writes happen before the change is applied in memory and acknowledged, so an {@code ack}
 * means the update is durable. Methods that take a {@link Room} expect the caller to hold its
 * monitor. Every method throws {@link RoomStoreUnavailableException} if the store fails.
 */
public interface RoomPersistenceService {

    /**
     * The stored lineage for the document, or a new one seeded from {@code document}.
     *
     * <p>A stored lineage is kept when it still matches the document's revision, or when it holds
     * edits no save has covered (the session then wins on its next save, as it does live). It is
     * replaced only when the document was changed outside the session and nothing is unsaved.
     */
    Room open(UUID documentId, DocumentState document, Instant now);

    /** Stores {@code entry} (from {@link Room#next}) before it's appended to {@code room}. */
    void recordUpdate(Room room, Room.Entry entry, Instant now);

    /** Stores the compaction before {@link Room#compact} applies it. */
    void recordCompaction(Room room, long upToSeq, byte[] snapshot, Instant now);

    /** Stores the room's save position after a save to document-service. */
    void recordSave(Room room, Instant now);

    /** Forgets the document's lineage (the document was deleted). */
    void discard(UUID documentId);

    /**
     * Deletes fully saved lineages untouched since {@code cutoff}; documents in {@code live}
     * (rooms in memory) are kept. Lineages with unsaved edits are never purged.
     *
     * @return how many were deleted
     */
    int purgeStale(Instant cutoff, Collection<UUID> live);
}
