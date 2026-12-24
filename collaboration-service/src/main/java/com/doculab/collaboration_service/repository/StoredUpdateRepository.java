package com.doculab.collaboration_service.repository;

import com.doculab.collaboration_service.model.StoredUpdate;
import com.doculab.collaboration_service.model.StoredUpdateId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface StoredUpdateRepository extends JpaRepository<StoredUpdate, StoredUpdateId> {

    List<StoredUpdate> findByIdDocumentIdOrderByIdSeqAsc(UUID documentId);

    /** A plain insert (no select-before-merge); one runs for every relayed update. */
    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO collab_updates (document_id, seq, data) VALUES (:documentId, :seq, :data)",
            nativeQuery = true)
    int insert(@Param("documentId") UUID documentId, @Param("seq") long seq, @Param("data") byte[] data);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StoredUpdate u where u.id.documentId = :documentId and u.id.seq <= :upToSeq")
    int deleteUpTo(@Param("documentId") UUID documentId, @Param("upToSeq") long upToSeq);
}
