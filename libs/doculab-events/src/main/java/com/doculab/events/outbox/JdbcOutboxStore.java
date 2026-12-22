package com.doculab.events.outbox;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@link OutboxStore} on plain JDBC, so it joins whatever transaction the service already has
 * (JPA or JDBC) and needs no entity scanning in the service.
 */
public class JdbcOutboxStore implements OutboxStore {

    static final int MAX_ERROR_LENGTH = 500;

    private final JdbcTemplate jdbc;

    public JdbcOutboxStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(OutboxRecord r) {
        jdbc.update("""
                INSERT INTO outbox_events (event_id, topic, event_key, payload, created_at)
                VALUES (?, ?, ?, ?, ?)""",
                r.eventId(), r.topic(), r.key(), r.payload(), Timestamp.from(r.createdAt()));
    }

    @Override
    public List<OutboxRecord> lockNextBatch(int limit) {
        return jdbc.query("""
                SELECT event_id, topic, event_key, payload, created_at, attempts
                FROM outbox_events
                WHERE published_at IS NULL
                ORDER BY seq
                LIMIT ?
                FOR UPDATE SKIP LOCKED""",
                (rs, i) -> OutboxRecord.builder()
                        .eventId(rs.getObject("event_id", UUID.class))
                        .topic(rs.getString("topic"))
                        .key(rs.getString("event_key"))
                        .payload(rs.getString("payload"))
                        .createdAt(rs.getTimestamp("created_at").toInstant())
                        .attempts(rs.getInt("attempts"))
                        .build(),
                limit);
    }

    @Override
    public void markPublished(UUID eventId, Instant publishedAt) {
        jdbc.update("UPDATE outbox_events SET published_at = ?, last_error = NULL WHERE event_id = ?",
                Timestamp.from(publishedAt), eventId);
    }

    @Override
    public void markFailed(UUID eventId, String error) {
        jdbc.update("UPDATE outbox_events SET attempts = attempts + 1, last_error = ? WHERE event_id = ?",
                truncate(error), eventId);
    }

    @Override
    public int purgePublishedBefore(Instant cutoff) {
        return jdbc.update("DELETE FROM outbox_events WHERE published_at IS NOT NULL AND published_at < ?",
                Timestamp.from(cutoff));
    }

    @Override
    public long countPending() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE published_at IS NULL", Long.class);
        return n == null ? 0 : n;
    }

    static String truncate(String error) {
        if (error == null) {
            return null;
        }
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }
}
