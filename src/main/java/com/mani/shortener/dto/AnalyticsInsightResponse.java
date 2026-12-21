package com.mani.shortener.dto;

public record AnalyticsInsightResponse(
        String shortCode,
        String summary,
        boolean aiGenerated
) {}
