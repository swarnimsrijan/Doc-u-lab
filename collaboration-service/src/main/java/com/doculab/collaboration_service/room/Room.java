package com.doculab.collaboration_service.room;

import lombok.Builder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The live state of one document being co-edited.
 *
 * <p>The server doesn't interpret Yjs data. It keeps an ordered log of the opaque updates
 * clients send, numbered by {@code seq}, and replays it to anyone who joins. Every client seeds its
 * Yjs document identically from {@link #baseContent()} (fixed for the room's lifetime), so applying
 * the log converges. Editors periodically send a merged snapshot that replaces the log prefix it
 * covers, which keeps the log short.
 *
 * <p>The room is also stored (see {@code RoomPersistenceService}), so its {@link #roomId()} and log
 * outlive the in-memory copy: an idle eviction or a restart restores the same lineage.
 *
 * <p>All methods are called while holding the room's monitor ({@code synchronized (room)}).
 */
public final class Room {

    /** One stored update; after compaction the first entry is a merged snapshot. */
    public record Entry(long seq, byte[] data) {
    }

    private final String roomId;
    private final UUID documentId;
    private final String baseContent;
    private final List<Entry> log = new ArrayList<>();
    private final Map<String, Member> members = new LinkedHashMap<>();
    private long seq;
    private long savedRevision;
    private String savedText;
    private long savedSeq;
    private boolean compactionRequested;
    private Instant emptySince;

    /** Lock taken (instead of the room monitor) while a save is in flight to document-service. */
    private final Object saveLock = new Object();

    /**
     * A new lineage needs {@code documentId}, {@code baseContent}, {@code savedRevision} (the
     * document's revision) and {@code now}; a restored one also passes its stored fields.
     *
     * @param roomId    lineage id; a new random one when null
     * @param savedText defaults to {@code baseContent}
     * @param log       stored entries in seq order, none above {@code seq}
     * @param now       when the room was created (it starts empty)
     */
    @Builder
    private Room(String roomId, UUID documentId, String baseContent, long savedRevision, String savedText,
                 long seq, long savedSeq, List<Entry> log, Instant now) {
        if (documentId == null || baseContent == null || now == null) {
            throw new IllegalArgumentException("documentId, baseContent and now are required");
        }
        this.roomId = roomId == null ? UUID.randomUUID().toString() : roomId;
        this.documentId = documentId;
        this.baseContent = baseContent;
        this.savedRevision = savedRevision;
        this.savedText = savedText == null ? baseContent : savedText;
        this.seq = seq;
        this.savedSeq = savedSeq;
        this.emptySince = now;
        long previous = 0;
        for (Entry entry : log == null ? List.<Entry>of() : log) {
            if (entry.seq() <= previous || entry.seq() > seq) {
                throw new IllegalArgumentException("log entries must be in seq order and at most seq");
            }
            previous = entry.seq();
            this.log.add(entry);
        }
    }

    public Object saveLock() {
        return saveLock;
    }

    public String roomId() {
        return roomId;
    }

    public UUID documentId() {
        return documentId;
    }

    public String baseContent() {
        return baseContent;
    }

    public long seq() {
        return seq;
    }

    public List<Entry> log() {
        return List.copyOf(log);
    }

    public int logSize() {
        return log.size();
    }

    /** The entry {@code update} will become; store it, then {@link #append(Entry)} it. */
    public Entry next(byte[] update) {
        return new Entry(seq + 1, update);
    }

    public long append(Entry entry) {
        if (entry.seq() != seq + 1) {
            throw new IllegalStateException("expected seq " + (seq + 1) + " but got " + entry.seq());
        }
        log.add(entry);
        seq = entry.seq();
        return seq;
    }

    public long append(byte[] update) {
        return append(next(update));
    }

    /** True if {@code upToSeq} is inside the log, i.e. {@link #compact} would accept it. */
    public boolean canCompact(long upToSeq) {
        return upToSeq >= 1 && upToSeq <= seq;
    }

    /**
     * Replaces every entry up to {@code upToSeq} with one merged snapshot. The sender has applied all
     * of them (they're delivered in order), so the snapshot contains them; later entries are kept.
     *
     * @return false if {@code upToSeq} is outside the log
     */
    public boolean compact(long upToSeq, byte[] snapshot) {
        if (!canCompact(upToSeq)) {
            return false;
        }
        log.removeIf(e -> e.seq() <= upToSeq);
        log.addFirst(new Entry(upToSeq, snapshot));
        compactionRequested = false;
        return true;
    }

    /** True the first time the log grows past {@code threshold} since the last compaction. */
    public boolean needsCompaction(int threshold) {
        if (log.size() > threshold && !compactionRequested) {
            compactionRequested = true;
            return true;
        }
        return false;
    }

    public long savedRevision() {
        return savedRevision;
    }

    public String savedText() {
        return savedText;
    }

    public long savedSeq() {
        return savedSeq;
    }

    public void saved(long revision, String text, long upToSeq) {
        this.savedRevision = revision;
        this.savedText = text;
        this.savedSeq = Math.max(savedSeq, upToSeq);
    }

    /** Edits exist that no save has covered yet. */
    public boolean hasUnsavedUpdates() {
        return seq > savedSeq;
    }

    public void addMember(Member member) {
        members.put(member.session().getId(), member);
        emptySince = null;
    }

    public Member removeMember(String sessionId, Instant now) {
        Member removed = members.remove(sessionId);
        if (members.isEmpty()) {
            emptySince = now;
        }
        return removed;
    }

    public Member member(String sessionId) {
        return members.get(sessionId);
    }

    public Collection<Member> members() {
        return List.copyOf(members.values());
    }

    public int memberCount() {
        return members.size();
    }

    /** When the last member left, or null while anyone is connected. */
    public Instant emptySince() {
        return emptySince;
    }
}
