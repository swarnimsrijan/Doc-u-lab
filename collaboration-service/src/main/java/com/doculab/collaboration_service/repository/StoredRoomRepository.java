package com.doculab.collaboration_service.repository;

import com.doculab.collaboration_service.model.StoredRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public interface StoredRoomRepository extends JpaRepository<StoredRoom, UUID> {

    /**
     * Marks the lineage as in use. Taking the row lock here means a concurrent
     * {@link #deleteStale} either ran before (0 rows) or re-checks {@code updated_at} and skips it.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update StoredRoom r set r.updatedAt = :now where r.documentId = :documentId")
    int touch(@Param("documentId") UUID documentId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update StoredRoom r set r.seq = :seq, r.updatedAt = :now where r.documentId = :documentId")
    int advance(@Param("documentId") UUID documentId, @Param("seq") long seq, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update StoredRoom r
               set r.savedSeq = :savedSeq, r.savedRevision = :savedRevision, r.savedText = :savedText,
                   r.updatedAt = :now
             where r.documentId = :documentId
            """)
    int markSaved(@Param("documentId") UUID documentId, @Param("savedSeq") long savedSeq,
                  @Param("savedRevision") long savedRevision, @Param("savedText") String savedText,
                  @Param("now") Instant now);

    /** Rows go with their updates (ON DELETE CASCADE). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StoredRoom r where r.documentId = :documentId")
    int deleteRoom(@Param("documentId") UUID documentId);

    /** Fully saved lineages untouched since {@code cutoff}, except the documents in {@code keep}. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from StoredRoom r
             where r.updatedAt < :cutoff and r.seq = r.savedSeq and r.documentId not in :keep
            """)
    int deleteStale(@Param("cutoff") Instant cutoff, @Param("keep") Collection<UUID> keep);
}
