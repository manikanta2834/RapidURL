package com.mani.shortener.cache;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis cache-aside implementation with:
 * - TTL capped at URL expiration
 * - Short-TTL negative caching for 404 protection
 * - Graceful degradation to PostgreSQL on Redis failures
 */
@Service
public class RedisUrlCacheService implements UrlCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisUrlCacheService.class);
    private static final String URL_KEY_PREFIX = "url:v1:";
    private static final String NEG_KEY_PREFIX = "url:neg:v1:";
    private static final String NO_EXPIRY_SENTINEL = "-1";

    private final StringRedisTemplate redisTemplate;
    private final Duration defaultCacheTtl;
    private final Duration negativeCacheTtl;
    private final Clock clock;

    public RedisUrlCacheService(
            StringRedisTemplate redisTemplate,
            @Value("${app.cache.ttl-minutes:60}") long cacheTtlMinutes,
            @Value("${app.cache.negative-ttl-seconds:60}") long negativeTtlSeconds,
            Clock clock) {
        this.redisTemplate = redisTemplate;
        this.defaultCacheTtl = Duration.ofMinutes(cacheTtlMinutes);
        this.negativeCacheTtl = Duration.ofSeconds(negativeTtlSeconds);
        this.clock = clock;
    }

    @Override
    public LookupResult get(String code) {
        try {
            String raw = redisTemplate.opsForValue().get(URL_KEY_PREFIX + code);
            if (raw != null) {
                return parseHit(raw);
            }
            String neg = redisTemplate.opsForValue().get(NEG_KEY_PREFIX + code);
            if (neg != null) {
                return new LookupResult.NegativeHit();
            }
        } catch (DataAccessException ex) {
            log.warn("Redis read failed for code={}; falling back to PostgreSQL: {}", code, ex.getMessage());
        }
        return new LookupResult.Miss();
    }

    @Override
    public void put(String code, String longUrl, Instant expiresAt) {
        Duration ttl = computeEffectiveTtl(expiresAt);
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        String payload = encodePayload(longUrl, expiresAt);
        try {
            redisTemplate.opsForValue().set(URL_KEY_PREFIX + code, payload, ttl);
            redisTemplate.delete(NEG_KEY_PREFIX + code);
        } catch (DataAccessException ex) {
            log.warn("Redis write failed for code={}; continuing without cache: {}", code, ex.getMessage());
        }
    }

    @Override
    public void putNegative(String code) {
        if (negativeCacheTtl.isZero() || negativeCacheTtl.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(NEG_KEY_PREFIX + code, "1", negativeCacheTtl);
        } catch (DataAccessException ex) {
            log.warn("Redis negative-cache write failed for code={}: {}", code, ex.getMessage());
        }
    }

    @Override
    public void evict(String code) {
        try {
            redisTemplate.delete(List.of(URL_KEY_PREFIX + code, NEG_KEY_PREFIX + code));
        } catch (DataAccessException ex) {
            log.warn("Redis eviction failed for code={}: {}", code, ex.getMessage());
        }
    }

    Duration computeEffectiveTtl(Instant expiresAt) {
        if (expiresAt == null) {
            return defaultCacheTtl;
        }
        Duration remaining = Duration.between(clock.instant(), expiresAt);
        if (remaining.isZero() || remaining.isNegative()) {
            return Duration.ZERO;
        }
        return remaining.compareTo(defaultCacheTtl) < 0 ? remaining : defaultCacheTtl;
    }

    private String encodePayload(String longUrl, Instant expiresAt) {
        String expiryPart = expiresAt == null ? NO_EXPIRY_SENTINEL : String.valueOf(expiresAt.toEpochMilli());
        return expiryPart + "|" + longUrl;
    }

    private LookupResult parseHit(String raw) {
        int sep = raw.indexOf('|');
        if (sep <= 0 || sep == raw.length() - 1) {
            return new LookupResult.Miss();
        }
        String expiryPart = raw.substring(0, sep);
        String longUrl = raw.substring(sep + 1);
        try {
            Instant expiresAt = NO_EXPIRY_SENTINEL.equals(expiryPart)
                    ? null
                    : Instant.ofEpochMilli(Long.parseLong(expiryPart));
            return new LookupResult.Hit(longUrl, expiresAt);
        } catch (NumberFormatException ex) {
            log.warn("Ignoring malformed cache payload for expiryPart={}", expiryPart);
            return new LookupResult.Miss();
        }
    }
}
