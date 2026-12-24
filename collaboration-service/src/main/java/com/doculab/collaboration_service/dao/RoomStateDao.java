package com.doculab.collaboration_service.dao;

import com.doculab.collaboration_service.model.StoredRoom;
import com.doculab.collaboration_service.model.StoredUpdate;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes stored co-editing lineages. Callers own the transaction. */
public interface RoomStateDao {

    /** The stored lineage, marked as used at {@code now}. */
    Optional<StoredRoom> touchAndFind(UUID documentId, Instant now);

    List<StoredUpdate> updates(UUID documentId);

    void insert(StoredRoom room, List<StoredUpdate> log);

    /** @return false if the document has no stored lineage */
    boolean delete(UUID documentId);

    /**
     * Appends update {@code seq}; it must follow the stored seq.
     *
     * @return false if the lineage row is missing (it was purged or never stored)
     */
    boolean append(UUID documentId, long seq, byte[] data, Instant now);

    /** Replaces the log up to {@code upToSeq} with {@code snapshot}. */
    void compact(UUID documentId, long upToSeq, byte[] snapshot, Instant now);

    /** @return false if the lineage row is missing */
    boolean markSaved(UUID documentId, long savedSeq, long savedRevision, String savedText, Instant now);

    /** Deletes fully saved lineages untouched since {@code cutoff}, except {@code keep}. */
    int deleteStale(Instant cutoff, Collection<UUID> keep);
}
