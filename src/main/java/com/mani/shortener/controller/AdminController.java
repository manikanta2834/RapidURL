package com.mani.shortener.controller;

import com.mani.shortener.dto.SystemMetricsResponse;
import com.mani.shortener.monitoring.MetricsService;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only operational metrics and dependency health summary.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final MetricsService metricsService;
    private final DataSource dataSource;
    private final RedisConnectionFactory redisConnectionFactory;

    public AdminController(
            MetricsService metricsService,
            DataSource dataSource,
            RedisConnectionFactory redisConnectionFactory) {
        this.metricsService = metricsService;
        this.dataSource = dataSource;
        this.redisConnectionFactory = redisConnectionFactory;
    }

    @GetMapping("/system-metrics")
    public ResponseEntity<SystemMetricsResponse> getSystemMetrics() {
        long hits = metricsService.getCacheHitCount();
        long misses = metricsService.getCacheMissCount();
        long totalLookups = hits + misses;
        double hitRatio = totalLookups == 0 ? 0.0 : Math.round((hits * 1000.0) / totalLookups) / 10.0;

        return ResponseEntity.ok(new SystemMetricsResponse(
                metricsService.getCreateCount(),
                metricsService.getRedirectCount(),
                hits,
                misses,
                hitRatio,
                metricsService.getRateLimitRejectedCount(),
                metricsService.getAnalyticsPublishFailureCount(),
                checkPostgres(),
                checkRedis()
        ));
    }

    private String checkPostgres() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.setQueryTimeout(2);
            stmt.execute("SELECT 1");
            return "UP";
        } catch (Exception ex) {
            return "DOWN";
        }
    }

    private String checkRedis() {
        try (var conn = redisConnectionFactory.getConnection()) {
            String pong = conn.ping();
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception ex) {
            return "DOWN";
        }
    }
}
