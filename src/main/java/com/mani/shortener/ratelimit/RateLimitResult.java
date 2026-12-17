package com.mani.shortener.ratelimit;

/**
 * Outcome of a distributed rate-limit check.
 */
public record RateLimitResult(
        boolean allowed,
        long remaining,
        long retryAfterSeconds
) {}
