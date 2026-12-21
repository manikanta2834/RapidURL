package com.mani.shortener.controller;

import com.mani.shortener.dto.AnalyticsInsightResponse;
import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.service.AiAnalyticsInsightService;
import com.mani.shortener.service.AnalyticsQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes click analytics and AI traffic insights for shortened URLs.
 */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsQueryService analyticsQueryService;
    private final AiAnalyticsInsightService insightService;

    public AnalyticsController(
            AnalyticsQueryService analyticsQueryService,
            AiAnalyticsInsightService insightService) {
        this.analyticsQueryService = analyticsQueryService;
        this.insightService = insightService;
    }

    @GetMapping("/{code}")
    public ResponseEntity<AnalyticsResponse> getAnalytics(@PathVariable String code) {
        return ResponseEntity.ok(analyticsQueryService.getAnalytics(code));
    }

    @GetMapping("/{code}/insights")
    public ResponseEntity<AnalyticsInsightResponse> getInsights(@PathVariable String code) {
        return ResponseEntity.ok(insightService.getInsight(code));
    }
}
