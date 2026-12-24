package com.doculab.collaboration_service.dao.impl;

import com.doculab.collaboration_service.dao.RoomStateDao;
import com.doculab.collaboration_service.model.StoredRoom;
import com.doculab.collaboration_service.model.StoredUpdate;
import com.doculab.collaboration_service.repository.StoredRoomRepository;
import com.doculab.collaboration_service.repository.StoredUpdateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class RoomStateDaoImpl implements RoomStateDao {

    /** Stands in for an empty keep-list; no document has the nil UUID. */
    private static final Set<UUID> NOTHING = Set.of(new UUID(0, 0));

    private final StoredRoomRepository rooms;
    private final StoredUpdateRepository updates;

    @Override
    public Optional<StoredRoom> touchAndFind(UUID documentId, Instant now) {
        if (rooms.touch(documentId, now) == 0) {
            return Optional.empty();
        }
        return rooms.findById(documentId);
    }

    @Override
    public List<StoredUpdate> updates(UUID documentId) {
        return updates.findByIdDocumentIdOrderByIdSeqAsc(documentId);
    }

    @Override
    public void insert(StoredRoom room, List<StoredUpdate> log) {
        rooms.saveAndFlush(room);
        for (StoredUpdate entry : log) {
            updates.insert(room.getDocumentId(), entry.getId().getSeq(), entry.getData());
        }
    }

    @Override
    public boolean delete(UUID documentId) {
        return rooms.deleteRoom(documentId) > 0;
    }

    @Override
    public boolean append(UUID documentId, long seq, byte[] data, Instant now) {
        if (rooms.advance(documentId, seq, now) == 0) {
            return false;
        }
        updates.insert(documentId, seq, data);
        return true;
    }

    @Override
    public void compact(UUID documentId, long upToSeq, byte[] snapshot, Instant now) {
        updates.deleteUpTo(documentId, upToSeq);
        updates.insert(documentId, upToSeq, snapshot);
        rooms.touch(documentId, now);
    }

    @Override
    public boolean markSaved(UUID documentId, long savedSeq, long savedRevision, String savedText, Instant now) {
        return rooms.markSaved(documentId, savedSeq, savedRevision, savedText, now) > 0;
    }

    @Override
    public int deleteStale(Instant cutoff, Collection<UUID> keep) {
        return rooms.deleteStale(cutoff, keep.isEmpty() ? NOTHING : keep);
    }
}
