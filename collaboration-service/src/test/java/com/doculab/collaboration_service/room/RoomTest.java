package com.doculab.collaboration_service.room;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RoomTest {

    static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    static String s(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    Room room() {
        return new Room(UUID.randomUUID(), "base", 5, NOW);
    }

    @Test
    void appendNumbersUpdatesInOrder() {
        Room room = room();
        assertThat(room.append(b("a"))).isEqualTo(1);
        assertThat(room.append(b("b"))).isEqualTo(2);
        assertThat(room.log()).extracting(Room.Entry::seq).containsExactly(1L, 2L);
        assertThat(room.seq()).isEqualTo(2);
    }

    @Test
    void compactReplacesTheCoveredPrefixAndKeepsLaterUpdates() {
        Room room = room();
        room.append(b("a"));
        room.append(b("b"));
        room.append(b("c"));
        assertThat(room.compact(2, b("ab"))).isTrue();
        assertThat(room.log()).extracting(e -> e.seq() + ":" + s(e.data())).containsExactly("2:ab", "3:c");
        assertThat(room.seq()).isEqualTo(3);
        // A second compaction covering the snapshot replaces it too.
        assertThat(room.compact(3, b("abc"))).isTrue();
        assertThat(room.log()).extracting(e -> e.seq() + ":" + s(e.data())).containsExactly("3:abc");
    }

    @Test
    void compactRejectsSeqOutsideTheLog() {
        Room room = room();
        room.append(b("a"));
        assertThat(room.compact(0, b("x"))).isFalse();
        assertThat(room.compact(2, b("x"))).isFalse();
        assertThat(room.log()).hasSize(1);
    }

    @Test
    void compactionIsRequestedOnceUntilItHappens() {
        Room room = room();
        for (int i = 0; i < 4; i++) {
            room.append(b("u" + i));
        }
        assertThat(room.needsCompaction(3)).isTrue();
        assertThat(room.needsCompaction(3)).isFalse();
        room.compact(4, b("all"));
        for (int i = 0; i < 3; i++) {
            room.append(b("v" + i));
        }
        assertThat(room.needsCompaction(3)).isTrue();
    }

    @Test
    void baseContentNeverChangesButSavedStateDoes() {
        Room room = room();
        assertThat(room.savedText()).isEqualTo("base");
        assertThat(room.savedRevision()).isEqualTo(5);
        room.append(b("a"));
        assertThat(room.hasUnsavedUpdates()).isTrue();
        room.saved(6, "base + a", 1);
        assertThat(room.baseContent()).isEqualTo("base");
        assertThat(room.savedText()).isEqualTo("base + a");
        assertThat(room.savedRevision()).isEqualTo(6);
        assertThat(room.hasUnsavedUpdates()).isFalse();
        // An older save finishing late doesn't move savedSeq backwards.
        room.saved(6, "base + a", 0);
        assertThat(room.savedSeq()).isEqualTo(1);
    }

    @Test
    void emptySinceTracksMembership() {
        Room room = room();
        assertThat(room.emptySince()).isEqualTo(NOW);
        var registry = new RoomRegistry(new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
        Room kept = registry.getOrCreate(room.documentId(), () -> room);
        assertThat(kept).isSameAs(room);
        registry.evictIdle(NOW.plus(Duration.ofMinutes(5)), Duration.ofMinutes(10));
        assertThat(registry.get(room.documentId())).isSameAs(room);
        registry.evictIdle(NOW.plus(Duration.ofMinutes(11)), Duration.ofMinutes(10));
        assertThat(registry.get(room.documentId())).isNull();
    }
}
