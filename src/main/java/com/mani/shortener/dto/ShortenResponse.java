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
        Instant expiresAt
) {}
