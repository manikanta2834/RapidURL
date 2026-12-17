package com.mani.shortener.id;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Distributed ID generator backed by an atomic Redis Lua INCR script with offset.
 * Falls back to PostgreSQL sequence ({@link DatabaseSequenceIdGenerator}) if Redis is unavailable.
 */
@Primary
@Component
public class RedisSequenceIdGenerator implements IdGenerator {

    private static final Logger log = LoggerFactory.getLogger(RedisSequenceIdGenerator.class);
    private static final String SEQUENCE_KEY = "seq:url:id";

    private static final DefaultRedisScript<Long> INCR_WITH_OFFSET_SCRIPT = new DefaultRedisScript<>(
            """
            local val = redis.call('INCR', KEYS[1])
            if val == 1 then
                redis.call('SET', KEYS[1], ARGV[1])
                return tonumber(ARGV[1])
            end
            return val
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final IdGenerator fallbackGenerator;
    private final String offsetValue;

    public RedisSequenceIdGenerator(
            StringRedisTemplate redisTemplate,
            @Qualifier("databaseSequenceIdGenerator") IdGenerator fallbackGenerator,
            @Value("${app.id.redis-offset:100000000}") long offset) {
        if (offset < 2) {
            throw new IllegalArgumentException("app.id.redis-offset must be >= 2");
        }
        this.redisTemplate = redisTemplate;
        this.fallbackGenerator = fallbackGenerator;
        this.offsetValue = String.valueOf(offset);
    }

    @Override
    public long nextId() {
        try {
            Long id = redisTemplate.execute(
                    INCR_WITH_OFFSET_SCRIPT,
                    List.of(SEQUENCE_KEY),
                    offsetValue
            );
            if (id != null && id > 0) {
                return id;
            }
            log.warn("Redis ID script returned null/invalid value ({}); falling back to DB sequence", id);
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable during ID generation; falling back to PostgreSQL sequence: {}", ex.getMessage());
        }
        return fallbackGenerator.nextId();
    }
}
