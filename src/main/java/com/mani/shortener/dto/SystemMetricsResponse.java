package com.mani.shortener.dto;

/**
 * Lightweight system health and Micrometer counter snapshot exposed to ADMIN users.
 */
public record SystemMetricsResponse(
        long urlsCreated,
        long redirects,
        long cacheHits,
        long cacheMisses,
        double cacheHitRatioPercent,
        long rateLimitRejected,
        long analyticsPublishFailures,
        String postgresStatus,
        String redisStatus
) {}
