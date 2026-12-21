package com.mani.shortener.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.shortener.ai.AiClient;
import com.mani.shortener.dto.AnalyticsInsightResponse;
import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.dto.AnalyticsResponse.DailyClickStat;
import java.time.Duration;
import java.util.Comparator;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Generates natural-language traffic summaries for a short URL's analytics,
 * cached in Redis for 10 minutes with a deterministic fallback.
 */
@Service
public class AiAnalyticsInsightService {

    private static final Logger log = LoggerFactory.getLogger(AiAnalyticsInsightService.class);
    private static final String CACHE_PREFIX = "ai:insight:v1:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    private static final String SYSTEM_PROMPT = """
            You are a concise web analytics assistant. Summarize the link's click metrics in 2 clear sentences.
            Respond strictly as JSON: {"summary": "<2-sentence insight>"}.
            """;

    private final AnalyticsQueryService queryService;
    private final AiClient aiClient;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public AiAnalyticsInsightService(
            AnalyticsQueryService queryService,
            AiClient aiClient,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper) {
        this.queryService = queryService;
        this.aiClient = aiClient;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public AnalyticsInsightResponse getInsight(String shortCode) {
        AnalyticsResponse analytics = queryService.getAnalytics(shortCode);
        String cacheKey = CACHE_PREFIX + shortCode;

        Optional<AnalyticsInsightResponse> cached = readCache(cacheKey);
        if (cached.isPresent()) {
            return cached.get();
        }

        String prompt = "shortCode=" + analytics.shortCode()
                + ", totalClicks=" + analytics.totalClicks()
                + ", dailyClicks=" + analytics.dailyClicks();

        AnalyticsInsightResponse response = aiClient.generateJson(SYSTEM_PROMPT, prompt)
                .flatMap(raw -> parseAiSummary(shortCode, raw))
                .orElseGet(() -> fallbackInsight(analytics));

        writeCache(cacheKey, response);
        return response;
    }

    private Optional<AnalyticsInsightResponse> parseAiSummary(String shortCode, String json) {
        try {
            String summary = objectMapper.readTree(json).path("summary").asText("").trim();
            if (summary.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new AnalyticsInsightResponse(shortCode, summary, true));
        } catch (Exception ex) {
            log.warn("Unable to parse AI insight JSON: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private AnalyticsInsightResponse fallbackInsight(AnalyticsResponse analytics) {
        if (analytics.totalClicks() == 0) {
            return new AnalyticsInsightResponse(
                    analytics.shortCode(),
                    "No clicks have been recorded for /" + analytics.shortCode() + " yet.",
                    false
            );
        }
        Optional<DailyClickStat> peak = analytics.dailyClicks().stream()
                .max(Comparator.comparingLong(DailyClickStat::clicks));
        String peakText = peak.map(d -> " Peak day was " + d.date() + " with " + d.clicks() + " clicks.")
                .orElse("");
        return new AnalyticsInsightResponse(
                analytics.shortCode(),
                "Recorded " + analytics.totalClicks() + " total clicks across "
                        + analytics.dailyClicks().size() + " active day(s)." + peakText,
                false
        );
    }

    private Optional<AnalyticsInsightResponse> readCache(String key) {
        try {
            String raw = redisTemplate.opsForValue().get(key);
            if (raw != null) {
                return Optional.of(objectMapper.readValue(raw, AnalyticsInsightResponse.class));
            }
        } catch (DataAccessException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.debug("AI insight cache read skipped: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    private void writeCache(String key, AnalyticsInsightResponse response) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(response), CACHE_TTL);
        } catch (DataAccessException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.debug("AI insight cache write skipped: {}", ex.getMessage());
        }
    }
}
