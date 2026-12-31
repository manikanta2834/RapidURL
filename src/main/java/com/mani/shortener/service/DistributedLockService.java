package com.mani.shortener.service;

import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Lightweight Redis SET-NX-EX distributed lock for coordinating @Scheduled tasks across instances.
 */
@Service
public class DistributedLockService {

    private static final Logger log = LoggerFactory.getLogger(DistributedLockService.class);
    private final StringRedisTemplate redisTemplate;

    public DistributedLockService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public static DistributedLockService noop() {
        return new DistributedLockService(null);
    }

    public boolean tryAcquire(String lockKey, Duration ttl) {
        if (lockKey == null || lockKey.isBlank() || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return false;
        }
        if (redisTemplate == null) {
            return true;
        }
        try {
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, UUID.randomUUID().toString(), ttl);
            return Boolean.TRUE.equals(acquired);
        } catch (Exception ex) {
            log.warn("Distributed lock unavailable for key={}; proceeding locally: {}", lockKey, ex.getMessage());
            return true;
        }
    }
}
