package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mani.shortener.cache.RedisUrlCacheService;
import com.mani.shortener.cache.UrlCacheService.LookupResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RedisUrlCacheServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private Clock clock;
    private RedisUrlCacheService cacheService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        clock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC);
        cacheService = new RedisUrlCacheService(redisTemplate, 60, 60, clock);
    }

    @Test
    void shouldCapCacheTtlToUrlExpiration() {
        Instant expiresSoon = clock.instant().plusSeconds(120);
        cacheService.put("abc", "https://example.com", expiresSoon);

        verify(valueOps).set(eq("url:v1:abc"), any(), eq(Duration.ofSeconds(120)));
    }

    @Test
    void shouldNeverCacheAlreadyExpiredUrl() {
        Instant expired = clock.instant().minusSeconds(10);
        cacheService.put("abc", "https://example.com", expired);

        verify(valueOps, never()).set(any(), any(), any());
    }

    @Test
    void shouldReturnHitWhenCachedEntryExists() {
        long expiryMs = clock.instant().plusSeconds(300).toEpochMilli();
        when(valueOps.get("url:v1:abc")).thenReturn(expiryMs + "|https://example.com");

        LookupResult result = cacheService.get("abc");
        assertThat(result).isInstanceOf(LookupResult.Hit.class);
        LookupResult.Hit hit = (LookupResult.Hit) result;
        assertThat(hit.longUrl()).isEqualTo("https://example.com");
    }

    @Test
    void shouldReturnNegativeHitWhenNegativeKeyExists() {
        when(valueOps.get("url:v1:missing")).thenReturn(null);
        when(valueOps.get("url:neg:v1:missing")).thenReturn("1");

        assertThat(cacheService.get("missing")).isInstanceOf(LookupResult.NegativeHit.class);
    }

    @Test
    void shouldDegradeGracefullyToMissWhenRedisUnavailable() {
        when(valueOps.get("url:v1:abc"))
                .thenThrow(new DataAccessResourceFailureException("Redis down"));

        assertThat(cacheService.get("abc")).isInstanceOf(LookupResult.Miss.class);
    }

    @Test
    void shouldEvictBothPositiveAndNegativeKeys() {
        cacheService.evict("abc");
        verify(redisTemplate).delete(List.of("url:v1:abc", "url:neg:v1:abc"));
    }

    @Test
    void shouldTreatCorruptedCachePayloadAsMiss() {
        when(valueOps.get("url:v1:abc")).thenReturn("not_a_timestamp|https://example.com");

        assertThat(cacheService.get("abc")).isInstanceOf(LookupResult.Miss.class);
    }
}
