package com.doculab.document_service.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** The editable working copy of a document. One row per document. */
@Entity
@Table(name = "document_content")
@Getter
@Setter
public class DocumentContent {

    @Id
    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    /** SHA-256 of the content, hex. */
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    /** Incremented on every edit; clients send the revision they edited to detect conflicts. */
    @Column(name = "revision", nullable = false)
    private long revision;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
