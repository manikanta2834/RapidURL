package com.mani.shortener.dto;

import java.time.Instant;

public record WebhookResponse(
        String shortCode,
        String webhookUrl,
        long thresholdClicks,
        Instant triggeredAt
) {}
