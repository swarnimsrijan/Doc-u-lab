package com.doculab.collaboration_service.service.impl;

import com.doculab.collaboration_service.client.DocumentClient.DocumentState;
import com.doculab.collaboration_service.dao.RoomStateDao;
import com.doculab.collaboration_service.mapper.RoomMapper;
import com.doculab.collaboration_service.model.StoredRoom;
import com.doculab.collaboration_service.room.Room;
import com.doculab.collaboration_service.service.RoomPersistenceService;
import com.doculab.collaboration_service.service.RoomStoreUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class RoomPersistenceServiceImpl implements RoomPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(RoomPersistenceServiceImpl.class);

    private final RoomStateDao dao;
    private final RoomMapper mapper;
    private final TransactionTemplate tx;

    public RoomPersistenceServiceImpl(RoomStateDao dao, RoomMapper mapper, PlatformTransactionManager transactions) {
        this.dao = dao;
        this.mapper = mapper;
        this.tx = new TransactionTemplate(transactions);
    }

    @Override
    public Room open(UUID documentId, DocumentState document, Instant now) {
        return inTransaction("open", () -> {
            Optional<StoredRoom> stored = dao.touchAndFind(documentId, now);
            if (stored.isPresent()) {
                StoredRoom room = stored.get();
                if (room.hasUnsavedUpdates() || room.getSavedRevision() == document.revision()) {
                    return mapper.toRoom(room, dao.updates(documentId), now);
                }
                log.info("Document {} changed outside the session (revision {} -> {}); starting a new lineage",
                        documentId, room.getSavedRevision(), document.revision());
                dao.delete(documentId);
            }
            Room fresh = Room.builder()
                    .documentId(documentId)
                    .baseContent(document.content())
                    .savedRevision(document.revision())
                    .now(now)
                    .build();
            dao.insert(mapper.toStored(fresh, now), mapper.toStoredLog(fresh));
            return fresh;
        });
    }

    @Override
    public void recordUpdate(Room room, Room.Entry entry, Instant now) {
        inTransaction("update", () -> {
            if (!dao.append(room.documentId(), entry.seq(), entry.data(), now)) {
                // The row went missing (purged while the room was idle in memory): store it again.
                log.warn("Lineage for document {} was missing from the store; re-storing it", room.documentId());
                dao.insert(mapper.toStored(room, now), mapper.toStoredLog(room));
                dao.append(room.documentId(), entry.seq(), entry.data(), now);
            }
            return null;
        });
    }

    @Override
    public void recordCompaction(Room room, long upToSeq, byte[] snapshot, Instant now) {
        inTransaction("compaction", () -> {
            dao.compact(room.documentId(), upToSeq, snapshot, now);
            return null;
        });
    }

    @Override
    public void recordSave(Room room, Instant now) {
        inTransaction("save", () -> {
            dao.markSaved(room.documentId(), room.savedSeq(), room.savedRevision(), room.savedText(), now);
            return null;
        });
    }

    @Override
    public void discard(UUID documentId) {
        inTransaction("discard", () -> dao.delete(documentId));
    }

    @Override
    public int purgeStale(Instant cutoff, Collection<UUID> live) {
        return inTransaction("purge", () -> dao.deleteStale(cutoff, live));
    }

    private <T> T inTransaction(String what, Supplier<T> work) {
        try {
            return tx.execute(status -> work.get());
        } catch (DataAccessException | TransactionException e) {
            throw new RoomStoreUnavailableException("co-editing store failed during " + what, e);
        }
    }
}
