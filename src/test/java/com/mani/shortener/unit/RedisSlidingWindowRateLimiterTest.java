package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mani.shortener.ratelimit.RateLimitResult;
import com.mani.shortener.ratelimit.RedisSlidingWindowRateLimiter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisSlidingWindowRateLimiterTest {

    private StringRedisTemplate redisTemplate;
    private RedisSlidingWindowRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC);
        rateLimiter = new RedisSlidingWindowRateLimiter(redisTemplate, clock);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowWhenUnderLimit() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(1L, 29L, 0L));

        RateLimitResult result = rateLimiter.tryAcquire("rl:create:1.2.3.4", 30, 60);

        assertThat(result.allowed()).isTrue();
        assertThat(result.remaining()).isEqualTo(29L);
        assertThat(result.retryAfterSeconds()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectWithRetryAfterWhenLimitExceeded() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(0L, 0L, 42L));

        RateLimitResult result = rateLimiter.tryAcquire("rl:create:1.2.3.4", 30, 60);

        assertThat(result.allowed()).isFalse();
        assertThat(result.remaining()).isZero();
        assertThat(result.retryAfterSeconds()).isEqualTo(42L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldFailOpenWhenRedisUnavailable() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("Redis down"));

        RateLimitResult result = rateLimiter.tryAcquire("rl:create:1.2.3.4", 30, 60);

        assertThat(result.allowed()).isTrue();
    }
}
