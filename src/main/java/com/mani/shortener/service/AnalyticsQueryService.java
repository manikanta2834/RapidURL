package com.mani.shortener.service;

import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.dto.AnalyticsResponse.DailyClickStat;
import com.mani.shortener.dto.AnalyticsResponse.RecentClick;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.repository.UrlMappingRepository;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queries aggregated daily click statistics and recent click activity from PostgreSQL.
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
        if (urlRepository.findByCode(shortCode).isEmpty()) {
            throw new UrlNotFoundException(shortCode);
        }

        List<DailyClickStat> daily = jdbcTemplate.query(
                """
                SELECT click_date, click_count
                FROM daily_click_stats
                WHERE short_code = ?
                ORDER BY click_date DESC
                LIMIT 90
                """,
                (rs, rowNum) -> {
                    Date d = rs.getDate("click_date");
                    return new DailyClickStat(d.toLocalDate(), rs.getLong("click_count"));
                },
                shortCode
        );

        long totalClicks = daily.stream().mapToLong(DailyClickStat::clicks).sum();

        List<RecentClick> recent = jdbcTemplate.query(
                """
                SELECT event_id, clicked_at, referrer, user_agent
                FROM click_events
                WHERE short_code = ?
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
                shortCode
        );

        return new AnalyticsResponse(shortCode, totalClicks, daily, recent);
    }
}
