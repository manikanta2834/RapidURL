package com.mani.shortener.analytics;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable click event published to Redis Streams on every successful redirect.
 */
public record ClickEvent(
        UUID eventId,
        String shortCode,
        Instant timestamp,
        String ipHash,
        String userAgent,
        String referrer
) {}
