package com.doculab.notification_service.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Someone a document is shared with (the owner is on {@link KnownDocument}). */
@Entity
@Table(name = "document_members")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class DocumentMember {

    @EmbeddedId
    private DocumentMemberId id;

    /** READER or EDITOR, as sent by document-service. */
    @Column(name = "role", nullable = false, length = 20)
    private String role;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
