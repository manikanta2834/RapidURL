package com.mani.shortener.service;

import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.dto.AnalyticsResponse.BreakdownItem;
import com.mani.shortener.dto.AnalyticsResponse.DailyClickStat;
import com.mani.shortener.dto.AnalyticsResponse.RecentClick;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.repository.UrlMappingRepository;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queries aggregated daily click statistics, QR scans, breakdowns, and recent click activity from PostgreSQL.
 */
@Service
public class AnalyticsQueryService {

    private final JdbcTemplate jdbcTemplate;
    private final UrlMappingRepository urlRepository;

    public AnalyticsQueryService(JdbcTemplate jdbcTemplate, UrlMappingRepository urlRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.urlRepository = urlRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(String shortCode) {
        return getAnalytics(shortCode, 30);
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(String shortCode, int rawDays) {
        if (urlRepository.findByCode(shortCode).isEmpty()) {
            throw new UrlNotFoundException(shortCode);
        }

        int days = rawDays == 7 ? 7 : 30;
        LocalDate startDate = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1L);
        Instant cutoff = startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Timestamp cutoffTs = Timestamp.from(cutoff);

        List<DailyClickStat> daily = jdbcTemplate.query(
                """
                SELECT click_date, click_count
                FROM daily_click_stats
                WHERE short_code = ? AND click_date >= ?
                ORDER BY click_date DESC
                LIMIT 30
                """,
                (rs, rowNum) -> {
                    Date d = rs.getDate("click_date");
                    return new DailyClickStat(d.toLocalDate(), rs.getLong("click_count"));
                },
                shortCode,
                Date.valueOf(startDate)
        );

        long totalClicks = daily.stream().mapToLong(DailyClickStat::clicks).sum();

        Long qrCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM click_events
                WHERE short_code = ? AND source = 'qr' AND clicked_at >= ?
                """,
                Long.class,
                shortCode,
                cutoffTs
        );
        long qrScans = qrCount != null ? qrCount : 0L;

        List<BreakdownItem> byReferrer = queryBreakdown(
                """
                SELECT COALESCE(NULLIF(TRIM(referrer), ''), 'Direct') AS label, COUNT(*) AS clicks
                FROM click_events
                WHERE short_code = ? AND clicked_at >= ?
                GROUP BY 1
                ORDER BY clicks DESC, label ASC
                LIMIT 8
                """,
                shortCode,
                cutoffTs
        );

        List<BreakdownItem> byDevice = queryBreakdown(
                """
                SELECT CASE
                    WHEN user_agent ~* 'bot|crawl|spider|slurp' THEN 'Bot'
                    WHEN user_agent ~* 'ipad|tablet' THEN 'Tablet'
                    WHEN user_agent ~* 'mobi|android|iphone' THEN 'Mobile'
                    WHEN user_agent IS NULL OR TRIM(user_agent) = '' THEN 'Unknown'
                    ELSE 'Desktop'
                END AS label,
                COUNT(*) AS clicks
                FROM click_events
                WHERE short_code = ? AND clicked_at >= ?
                GROUP BY 1
                ORDER BY clicks DESC, label ASC
                """,
                shortCode,
                cutoffTs
        );

        List<BreakdownItem> byCountry = queryBreakdown(
                """
                SELECT COALESCE(NULLIF(TRIM(country), ''), 'Unknown') AS label, COUNT(*) AS clicks
                FROM click_events
                WHERE short_code = ? AND clicked_at >= ?
                GROUP BY 1
                ORDER BY clicks DESC, label ASC
                LIMIT 8
                """,
                shortCode,
                cutoffTs
        );

        List<RecentClick> recent = jdbcTemplate.query(
                """
                SELECT event_id, clicked_at, referrer, user_agent
                FROM click_events
                WHERE short_code = ? AND clicked_at >= ?
                ORDER BY clicked_at DESC
                LIMIT 20
                """,
                (rs, rowNum) -> {
                    UUID eventId = UUID.fromString(rs.getString("event_id"));
                    Timestamp ts = rs.getTimestamp("clicked_at");
                    return new RecentClick(
                            eventId,
                            ts.toInstant(),
                            rs.getString("referrer"),
                            rs.getString("user_agent")
                    );
                },
                shortCode,
                cutoffTs
        );

        return new AnalyticsResponse(
                shortCode,
                totalClicks,
                daily,
                recent,
                days,
                qrScans,
                byReferrer,
                byDevice,
                byCountry
        );
    }

    private List<BreakdownItem> queryBreakdown(String sql, String shortCode, Timestamp cutoffTs) {
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new BreakdownItem(rs.getString("label"), rs.getLong("clicks")),
                shortCode,
                cutoffTs
        );
    }
}