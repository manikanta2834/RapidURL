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
        List<RecentClick> recentActivity,
        int days,
        long qrScans,
        List<BreakdownItem> byReferrer,
        List<BreakdownItem> byDevice,
        List<BreakdownItem> byCountry
) {
    public AnalyticsResponse(
            String shortCode,
            long totalClicks,
            List<DailyClickStat> dailyClicks,
            List<RecentClick> recentActivity) {
        this(shortCode, totalClicks, dailyClicks, recentActivity, 30, 0L, List.of(), List.of(), List.of());
    }

    public record DailyClickStat(LocalDate date, long clicks) {}

    public record BreakdownItem(String label, long clicks) {}

    public record RecentClick(
            UUID eventId,
            Instant timestamp,
            String referrer,
            String userAgent
    ) {}
}
