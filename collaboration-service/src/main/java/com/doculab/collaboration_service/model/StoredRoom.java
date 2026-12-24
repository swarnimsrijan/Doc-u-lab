package com.doculab.collaboration_service.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** The stored head of a document's co-editing lineage; its log is in {@link StoredUpdate}. */
@Entity
@Table(name = "collab_rooms")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoredRoom {

    @Id
    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    @Column(name = "base_content", nullable = false, updatable = false, columnDefinition = "text")
    private String baseContent;

    @Column(name = "seq", nullable = false)
    private long seq;

    @Column(name = "saved_seq", nullable = false)
    private long savedSeq;

    @Column(name = "saved_revision", nullable = false)
    private long savedRevision;

    @Column(name = "saved_text", nullable = false, columnDefinition = "text")
    private String savedText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Stored edits that no save to document-service has covered yet. */
    public boolean hasUnsavedUpdates() {
        return seq > savedSeq;
    }
}
