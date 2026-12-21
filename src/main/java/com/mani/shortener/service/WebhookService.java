package com.mani.shortener.service;

import com.mani.shortener.dto.WebhookRequest;
import com.mani.shortener.dto.WebhookResponse;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.security.WebhookUrlValidator;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookService {

    private final JdbcTemplate jdbcTemplate;
    private final UrlMappingRepository urlRepository;
    private final WebhookUrlValidator webhookValidator;

    public WebhookService(
            JdbcTemplate jdbcTemplate,
            UrlMappingRepository urlRepository,
            WebhookUrlValidator webhookValidator) {
        this.jdbcTemplate = jdbcTemplate;
        this.urlRepository = urlRepository;
        this.webhookValidator = webhookValidator;
    }

    @Transactional
    public WebhookResponse upsert(String shortCode, WebhookRequest request) {
        if (urlRepository.findByCode(shortCode).isEmpty()) {
            throw new UrlNotFoundException(shortCode);
        }
        String validatedUrl = webhookValidator.validate(request.webhookUrl());

        jdbcTemplate.update(
                """
                INSERT INTO url_webhooks (short_code, webhook_url, threshold_clicks, triggered_at)
                VALUES (?, ?, ?, NULL)
                ON CONFLICT (short_code)
                DO UPDATE SET
                    webhook_url = EXCLUDED.webhook_url,
                    threshold_clicks = EXCLUDED.threshold_clicks,
                    triggered_at = NULL
                """,
                shortCode,
                validatedUrl,
                request.thresholdClicks()
        );

        return new WebhookResponse(shortCode, validatedUrl, request.thresholdClicks(), null);
    }

    @Transactional(readOnly = true)
    public WebhookResponse get(String shortCode) {
        List<WebhookResponse> rows = jdbcTemplate.query(
                "SELECT short_code, webhook_url, threshold_clicks, triggered_at FROM url_webhooks WHERE short_code = ?",
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("triggered_at");
                    return new WebhookResponse(
                            rs.getString("short_code"),
                            rs.getString("webhook_url"),
                            rs.getLong("threshold_clicks"),
                            ts != null ? ts.toInstant() : null
                    );
                },
                shortCode
        );
        if (rows.isEmpty()) {
            throw new UrlNotFoundException(shortCode);
        }
        return rows.get(0);
    }
}
