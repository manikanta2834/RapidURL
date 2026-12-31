package com.mani.shortener.monitoring;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

/**
 * Centralized application metrics exposed via Micrometer / Prometheus.
 */
@Service
public class MetricsService {

    private final Counter createCount;
    private final Counter redirectCount;
    private final Counter cacheHitCount;
    private final Counter cacheMissCount;
    private final Counter cacheNegativeHitCount;
    private final Counter rateLimitRejectedCount;
    private final Counter analyticsPublishFailureCount;

    public MetricsService(MeterRegistry registry) {
        this.createCount = registry.counter("url.create.count");
        this.redirectCount = registry.counter("url.redirect.count");
        this.cacheHitCount = registry.counter("url.cache.hit");
        this.cacheMissCount = registry.counter("url.cache.miss");
        this.cacheNegativeHitCount = registry.counter("url.cache.negative_hit");
        this.rateLimitRejectedCount = registry.counter("url.ratelimit.rejected");
        this.analyticsPublishFailureCount = registry.counter("analytics.publish.failure");
    }

    public void recordCreate() {
        createCount.increment();
    }

    public void recordRedirect() {
        redirectCount.increment();
    }

    public void recordCacheHit() {
        cacheHitCount.increment();
    }

    public void recordCacheMiss() {
        cacheMissCount.increment();
    }

    public void recordCacheNegativeHit() {
        cacheNegativeHitCount.increment();
    }

    public void recordRateLimitRejected() {
        rateLimitRejectedCount.increment();
    }

    public void recordAnalyticsPublishFailure() {
        analyticsPublishFailureCount.increment();
    }

    public long getCreateCount() {
        return Math.round(createCount.count());
    }

    public long getRedirectCount() {
        return Math.round(redirectCount.count());
    }

    public long getCacheHitCount() {
        return Math.round(cacheHitCount.count());
    }

    public long getCacheMissCount() {
        return Math.round(cacheMissCount.count());
    }

    public long getRateLimitRejectedCount() {
        return Math.round(rateLimitRejectedCount.count());
    }

    public long getAnalyticsPublishFailureCount() {
        return Math.round(analyticsPublishFailureCount.count());
    }
}
