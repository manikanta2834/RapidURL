package com.mani.shortener.controller;

import com.mani.shortener.dto.AnalyticsInsightResponse;
import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.UrlOwnershipGuard;
import com.mani.shortener.service.AiAnalyticsInsightService;
import com.mani.shortener.service.AnalyticsQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes click analytics and AI traffic insights for shortened URLs.
 */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsQueryService analyticsQueryService;
    private final AiAnalyticsInsightService insightService;
    private final UrlOwnershipGuard ownershipGuard;

    public AnalyticsController(
            AnalyticsQueryService analyticsQueryService,
            AiAnalyticsInsightService insightService,
            UrlOwnershipGuard ownershipGuard) {
        this.analyticsQueryService = analyticsQueryService;
        this.insightService = insightService;
        this.ownershipGuard = ownershipGuard;
    }

    @GetMapping("/{code}")
    public ResponseEntity<AnalyticsResponse> getAnalytics(
            @PathVariable String code,
            @RequestParam(defaultValue = "30") int days,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ownershipGuard.requireOwnerOrAdmin(code, user);
        AnalyticsResponse response = days == 30
                ? analyticsQueryService.getAnalytics(code)
                : analyticsQueryService.getAnalytics(code, days);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{code}/insights")
    public ResponseEntity<AnalyticsInsightResponse> getInsights(
            @PathVariable String code,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ownershipGuard.requireOwnerOrAdmin(code, user);
        return ResponseEntity.ok(insightService.getInsight(code));
    }
}
