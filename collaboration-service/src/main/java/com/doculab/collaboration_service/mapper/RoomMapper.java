package com.doculab.collaboration_service.mapper;

import com.doculab.collaboration_service.model.StoredRoom;
import com.doculab.collaboration_service.model.StoredUpdate;
import com.doculab.collaboration_service.model.StoredUpdateId;
import com.doculab.collaboration_service.room.Room;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Converts between the live {@link Room} and its stored form. */
@Component
public class RoomMapper {

    public Room toRoom(StoredRoom stored, List<StoredUpdate> log, Instant now) {
        return Room.builder()
                .roomId(stored.getRoomId().toString())
                .documentId(stored.getDocumentId())
                .baseContent(stored.getBaseContent())
                .seq(stored.getSeq())
                .savedSeq(stored.getSavedSeq())
                .savedRevision(stored.getSavedRevision())
                .savedText(stored.getSavedText())
                .log(log.stream().map(u -> new Room.Entry(u.getId().getSeq(), u.getData())).toList())
                .now(now)
                .build();
    }

    /** Caller holds the room monitor. */
    public StoredRoom toStored(Room room, Instant now) {
        return StoredRoom.builder()
                .documentId(room.documentId())
                .roomId(UUID.fromString(room.roomId()))
                .baseContent(room.baseContent())
                .seq(room.seq())
                .savedSeq(room.savedSeq())
                .savedRevision(room.savedRevision())
                .savedText(room.savedText())
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /** Caller holds the room monitor. */
    public List<StoredUpdate> toStoredLog(Room room) {
        return room.log().stream()
                .map(e -> StoredUpdate.builder().id(StoredUpdateId.of(room.documentId(), e.seq())).data(e.data()).build())
                .toList();
    }
}
