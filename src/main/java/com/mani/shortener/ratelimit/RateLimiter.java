package com.mani.shortener.ratelimit;

public interface RateLimiter {
    RateLimitResult tryAcquire(String bucketKey, int limit, int windowSeconds);
}
