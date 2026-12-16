package com.doculab.collaboration_service.room;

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
 * <p>All methods are called while holding the room's monitor ({@code synchronized (room)}).
 */
public final class Room {

    /** One stored update; after compaction the first entry is a merged snapshot. */
    public record Entry(long seq, byte[] data) {
    }

    private final String roomId = UUID.randomUUID().toString();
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

    public Room(UUID documentId, String baseContent, long baseRevision, Instant now) {
        this.documentId = documentId;
        this.baseContent = baseContent;
        this.savedText = baseContent;
        this.savedRevision = baseRevision;
        this.emptySince = now;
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

    public long append(byte[] update) {
        seq++;
        log.add(new Entry(seq, update));
        return seq;
    }

    /**
     * Replaces every entry up to {@code upToSeq} with one merged snapshot. The sender has applied all
     * of them (they're delivered in order), so the snapshot contains them; later entries are kept.
     *
     * @return false if {@code upToSeq} is outside the log
     */
    public boolean compact(long upToSeq, byte[] snapshot) {
        if (upToSeq < 1 || upToSeq > seq) {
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
