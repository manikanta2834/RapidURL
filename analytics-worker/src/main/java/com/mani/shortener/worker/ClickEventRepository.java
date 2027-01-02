package com.mani.shortener.worker;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent batch persistence for click events, daily rollups, and dead-letter events.
 */
@Repository
public class ClickEventRepository {

    public record ParsedClickEvent(
            UUID eventId,
            String shortCode,
            Instant clickedAt,
            String ipHash,
            String userAgent,
            String referrer,
            String source,
            String country
    ) {
        public ParsedClickEvent(
                UUID eventId,
                String shortCode,
                Instant clickedAt,
                String ipHash,
                String userAgent,
                String referrer) {
            this(eventId, shortCode, clickedAt, ipHash, userAgent, referrer, "direct", null);
        }
    }

    public record TriggeredWebhook(String shortCode, String webhookUrl, long thresholdClicks, long totalClicks) {}

    private record DailyKey(String shortCode, LocalDate date) {}

    private final JdbcTemplate jdbcTemplate;

    public ClickEventRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void saveBatchIdempotently(List<ParsedClickEvent> events) {
        if (events.isEmpty()) {
            return;
        }

        Map<DailyKey, Long> insertedRollups = new HashMap<>();

        for (ParsedClickEvent event : events) {
            int inserted = jdbcTemplate.update(
                    """
                    INSERT INTO click_events (event_id, short_code, clicked_at, ip_hash, user_agent, referrer, source, country)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (event_id) DO NOTHING
                    """,
                    event.eventId(),
                    event.shortCode(),
                    Timestamp.from(event.clickedAt()),
                    event.ipHash(),
                    event.userAgent(),
                    event.referrer(),
                    "qr".equalsIgnoreCase(event.source()) ? "qr" : "direct",
                    event.country()
            );

            if (inserted > 0) {
                LocalDate utcDate = event.clickedAt().atZone(ZoneOffset.UTC).toLocalDate();
                insertedRollups.merge(new DailyKey(event.shortCode(), utcDate), 1L, Long::sum);
            }
        }

        for (Map.Entry<DailyKey, Long> entry : insertedRollups.entrySet()) {
            DailyKey key = entry.getKey();
            jdbcTemplate.update(
                    """
                    INSERT INTO daily_click_stats (short_code, click_date, click_count)
                    VALUES (?, ?, ?)
                    ON CONFLICT (short_code, click_date)
                    DO UPDATE SET click_count = daily_click_stats.click_count + EXCLUDED.click_count
                    """,
                    key.shortCode(),
                    Date.valueOf(key.date()),
                    entry.getValue()
            );
        }
    }

    public void saveDeadLetter(UUID eventId, String recordId, String payload, String errorMessage) {
        jdbcTemplate.update(
                """
                INSERT INTO dead_letter_events (event_id, stream_record_id, payload, error_message)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """,
                eventId,
                recordId,
                payload,
                errorMessage
        );
    }

    public List<TriggeredWebhook> claimTriggeredWebhooks(List<String> shortCodes) {
        if (shortCodes.isEmpty()) {
            return List.of();
        }
        List<TriggeredWebhook> triggered = new java.util.ArrayList<>();
        for (String code : shortCodes.stream().distinct().toList()) {
            List<TriggeredWebhook> candidates = jdbcTemplate.query(
                    """
                    SELECT w.short_code, w.webhook_url, w.threshold_clicks, COALESCE(SUM(d.click_count), 0) AS total_clicks
                    FROM url_webhooks w
                    LEFT JOIN daily_click_stats d ON d.short_code = w.short_code
                    WHERE w.short_code = ? AND w.triggered_at IS NULL
                    GROUP BY w.short_code, w.webhook_url, w.threshold_clicks
                    HAVING COALESCE(SUM(d.click_count), 0) >= w.threshold_clicks
                    """,
                    (rs, rowNum) -> new TriggeredWebhook(
                            rs.getString("short_code"),
                            rs.getString("webhook_url"),
                            rs.getLong("threshold_clicks"),
                            rs.getLong("total_clicks")
                    ),
                    code
            );
            for (TriggeredWebhook wh : candidates) {
                int claimed = jdbcTemplate.update(
                        "UPDATE url_webhooks SET triggered_at = NOW() WHERE short_code = ? AND triggered_at IS NULL",
                        wh.shortCode()
                );
                if (claimed > 0) {
                    triggered.add(wh);
                }
            }
        }
        return triggered;
    }
}
