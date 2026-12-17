package com.mani.shortener.ratelimit;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Atomic Redis Lua sliding-window rate limiter shared across all stateless application instances.
 */
@Service
public class RedisSlidingWindowRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisSlidingWindowRateLimiter.class);

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>(
            """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local windowMs = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            local member = ARGV[4]
            local cutoff = now - windowMs

            redis.call('ZREMRANGEBYSCORE', key, '-inf', cutoff)
            local count = redis.call('ZCARD', key)

            if count < limit then
                redis.call('ZADD', key, now, member)
                redis.call('PEXPIRE', key, windowMs)
                return {1, limit - count - 1, 0}
            end

            local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
            local retryAfterMs = 1000
            if oldest[2] ~= nil then
                retryAfterMs = math.max(1000, windowMs - (now - tonumber(oldest[2])))
            end
            return {0, 0, math.ceil(retryAfterMs / 1000)}
            """,
            List.class
    );

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    public RedisSlidingWindowRateLimiter(StringRedisTemplate redisTemplate, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.clock = clock;
    }

    @Override
    public RateLimitResult tryAcquire(String bucketKey, int limit, int windowSeconds) {
        long nowMs = clock.millis();
        long windowMs = windowSeconds * 1000L;
        String member = nowMs + "-" + UUID.randomUUID();

        try {
            List<?> res = redisTemplate.execute(
                    SLIDING_WINDOW_SCRIPT,
                    List.of(bucketKey),
                    String.valueOf(nowMs),
                    String.valueOf(windowMs),
                    String.valueOf(limit),
                    member
            );
            if (res == null || res.size() < 3) {
                return new RateLimitResult(true, limit, 0);
            }
            boolean allowed = toLong(res.get(0)) == 1L;
            long remaining = toLong(res.get(1));
            long retryAfter = toLong(res.get(2));
            return new RateLimitResult(allowed, remaining, retryAfter);
        } catch (DataAccessException ex) {
            log.warn("Redis rate-limiter unavailable (failing open) for key={}: {}", bucketKey, ex.getMessage());
            return new RateLimitResult(true, limit, 0);
        }
    }

    private long toLong(Object value) {
        if (value instanceof Number num) {
            return num.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }
}
