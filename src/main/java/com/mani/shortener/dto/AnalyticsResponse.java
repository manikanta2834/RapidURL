package com.mani.shortener.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Aggregated and recent click analytics for a short code.
 */
public record AnalyticsResponse(
        String shortCode,
        long totalClicks,
        List<DailyClickStat> dailyClicks,
        List<RecentClick> recentActivity
) {
    public record DailyClickStat(LocalDate date, long clicks) {}

    public record RecentClick(
            UUID eventId,
            Instant timestamp,
            String referrer,
            String userAgent
    ) {}
}
