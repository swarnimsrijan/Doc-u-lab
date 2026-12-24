package com.doculab.collaboration_service.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One opaque Yjs update in a lineage's log (after compaction the first is a merged snapshot). */
@Entity
@Table(name = "collab_updates")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoredUpdate {

    @EmbeddedId
    private StoredUpdateId id;

    @Column(name = "data", nullable = false, updatable = false)
    private byte[] data;
}
