package com.codeeval.events.consumer;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Clock;

/**
 * Keeps processed event ids in the consuming service's own database (table
 * {@code processed_events}). Each service has its own copy of this table.
 */
public class JdbcProcessedEventStore implements ProcessedEventStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public JdbcProcessedEventStore(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS processed_events (
                    consumer     VARCHAR(100) NOT NULL,
                    event_id     VARCHAR(200) NOT NULL,
                    processed_at TIMESTAMP    NOT NULL,
                    PRIMARY KEY (consumer, event_id))""");
    }

    @Override
    public boolean isProcessed(String consumer, String eventId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM processed_events WHERE consumer = ? AND event_id = ?",
                Integer.class, consumer, eventId);
        return count != null && count > 0;
    }

    @Override
    public void markProcessed(String consumer, String eventId) {
        try {
            jdbc.update("INSERT INTO processed_events (consumer, event_id, processed_at) VALUES (?, ?, ?)",
                    consumer, eventId, Timestamp.from(clock.instant()));
        } catch (DuplicateKeyException alreadyThere) {
            // Another delivery of the same event got here first: nothing to do.
        }
    }
}
