package com.mani.shortener.id;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Durable PostgreSQL sequence-backed ID generator.
 * Acts as the primary allocator in Phase 1 and the resilient fallback when Redis is unavailable.
 */
@Component("databaseSequenceIdGenerator")
public class DatabaseSequenceIdGenerator implements IdGenerator {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseSequenceIdGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public long nextId() {
        Long next = jdbcTemplate.queryForObject("SELECT nextval('url_id_seq')", Long.class);
        if (next == null) {
            throw new IllegalStateException("PostgreSQL sequence url_id_seq returned null");
        }
        return next;
    }
}
