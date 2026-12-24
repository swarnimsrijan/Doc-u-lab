package com.doculab.collaboration_service.service.impl;

import com.doculab.collaboration_service.client.AccessLevel;
import com.doculab.collaboration_service.client.DocumentClient.DocumentState;
import com.doculab.collaboration_service.dao.RoomStateDao;
import com.doculab.collaboration_service.mapper.RoomMapper;
import com.doculab.collaboration_service.model.StoredRoom;
import com.doculab.collaboration_service.room.Room;
import com.doculab.collaboration_service.service.RoomStoreUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoomPersistenceServiceImplTest {

    static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
    static final UUID DOC = UUID.randomUUID();
    static final UUID LINEAGE = UUID.randomUUID();

    RoomStateDao dao;
    RoomPersistenceServiceImpl service;

    @BeforeEach
    void setUp() {
        dao = mock(RoomStateDao.class);
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new RoomPersistenceServiceImpl(dao, new RoomMapper(), transactions);
    }

    static StoredRoom stored(long seq, long savedSeq, long savedRevision) {
        return StoredRoom.builder().documentId(DOC).roomId(LINEAGE).baseContent("base").seq(seq).savedSeq(savedSeq)
                .savedRevision(savedRevision).savedText("saved").createdAt(NOW).updatedAt(NOW).build();
    }

    static DocumentState document(long revision) {
        return new DocumentState("current text", revision, AccessLevel.OWNER);
    }

    @Test
    void noStoredLineageStartsANewOneFromTheDocument() {
        when(dao.touchAndFind(DOC, NOW)).thenReturn(Optional.empty());
        Room room = service.open(DOC, document(4), NOW);
        assertThat(room.baseContent()).isEqualTo("current text");
        assertThat(room.savedRevision()).isEqualTo(4);
        verify(dao).insert(any(), eq(List.of()));
    }

    @Test
    void storedLineageAtTheSameRevisionIsRestored() {
        when(dao.touchAndFind(DOC, NOW)).thenReturn(Optional.of(stored(3, 3, 4)));
        Room room = service.open(DOC, document(4), NOW);
        assertThat(room.roomId()).isEqualTo(LINEAGE.toString());
        assertThat(room.baseContent()).isEqualTo("base");
        assertThat(room.seq()).isEqualTo(3);
        verify(dao, never()).delete(any());
        verify(dao, never()).insert(any(), any());
    }

    @Test
    void storedLineageWithUnsavedEditsIsKeptEvenIfTheDocumentChanged() {
        when(dao.touchAndFind(DOC, NOW)).thenReturn(Optional.of(stored(5, 3, 4)));
        Room room = service.open(DOC, document(9), NOW);
        assertThat(room.roomId()).isEqualTo(LINEAGE.toString());
        assertThat(room.hasUnsavedUpdates()).isTrue();
        verify(dao, never()).delete(any());
    }

    @Test
    void savedLineageIsReplacedWhenTheDocumentChangedOutside() {
        when(dao.touchAndFind(DOC, NOW)).thenReturn(Optional.of(stored(3, 3, 4)));
        Room room = service.open(DOC, document(5), NOW);
        assertThat(room.roomId()).isNotEqualTo(LINEAGE.toString());
        assertThat(room.baseContent()).isEqualTo("current text");
        verify(dao).delete(DOC);
        verify(dao).insert(any(), any());
    }

    @Test
    void missingRowIsReStoredBeforeTheUpdate() {
        Room room = Room.builder().documentId(DOC).baseContent("b").now(NOW).build();
        Room.Entry entry = room.next(new byte[] {1});
        when(dao.append(DOC, 1, entry.data(), NOW)).thenReturn(false).thenReturn(true);
        service.recordUpdate(room, entry, NOW);
        verify(dao).insert(any(), any());
    }

    @Test
    void storeFailuresBecomeRoomStoreUnavailable() {
        when(dao.append(any(), anyLong(), any(), any())).thenThrow(new DataAccessResourceFailureException("down"));
        Room room = Room.builder().documentId(DOC).baseContent("b").now(NOW).build();
        assertThatThrownBy(() -> service.recordUpdate(room, room.next(new byte[] {1}), NOW))
                .isInstanceOf(RoomStoreUnavailableException.class);
    }
}
