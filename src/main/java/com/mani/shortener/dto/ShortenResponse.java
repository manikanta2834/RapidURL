package com.mani.shortener.dto;

import java.time.Instant;

/**
 * Response payload returned after creating a short URL.
 */
public record ShortenResponse(
        String code,
        String shortUrl,
        String originalUrl,
        Instant createdAt,
        Instant expiresAt,
        boolean customAlias,
        String category,
        long totalClicks
) {
    public ShortenResponse(
            String code,
            String shortUrl,
            String originalUrl,
            Instant createdAt,
            Instant expiresAt) {
        this(code, shortUrl, originalUrl, createdAt, expiresAt, false, null, 0L);
    }

    public ShortenResponse(
            String code,
            String shortUrl,
            String originalUrl,
            Instant createdAt,
            Instant expiresAt,
            boolean customAlias,
            String category) {
        this(code, shortUrl, originalUrl, createdAt, expiresAt, customAlias, category, 0L);
    }
}
