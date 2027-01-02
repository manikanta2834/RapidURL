package com.mani.shortener.analytics;

import com.mani.shortener.monitoring.MetricsService;
import jakarta.annotation.PreDestroy;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisStreamCommands.XAddOptions;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Publishes click events to Redis Streams asynchronously using a bounded executor
 * so analytics never blocks or fails redirect responses.
 */
@Service
public class RedisStreamClickEventPublisher implements ClickEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamClickEventPublisher.class);
    private static final int MAX_STREAM_LEN = 100_000;

    private final StringRedisTemplate redisTemplate;
    private final String streamKey;
    private final MetricsService metricsService;
    private final ExecutorService executor;

    public RedisStreamClickEventPublisher(
            StringRedisTemplate redisTemplate,
            MetricsService metricsService,
            @Value("${app.analytics.stream-key:stream:clicks}") String streamKey) {
        this.redisTemplate = redisTemplate;
        this.metricsService = metricsService;
        this.streamKey = streamKey;
        this.executor = new ThreadPoolExecutor(
                2,
                4,
                30,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(4096),
                new ThreadPoolExecutor.DiscardOldestPolicy()
        );
    }

    @Override
    public void publish(ClickEvent event) {
        executor.execute(() -> publishSync(event));
    }

    void publishSync(ClickEvent event) {
        try {
            Map<String, String> fields = Map.of(
                    "eventId", event.eventId().toString(),
                    "shortCode", event.shortCode(),
                    "timestamp", event.timestamp().toString(),
                    "ipHash", event.ipHash(),
                    "userAgent", truncate(event.userAgent(), 512),
                    "referrer", truncate(event.referrer(), 2048),
                    "source", "qr".equalsIgnoreCase(event.source()) ? "qr" : "direct",
                    "country", truncate(event.country(), 64)
            );
            MapRecord<String, String, String> record = MapRecord.create(streamKey, fields);
            redisTemplate.opsForStream().add(
                    record,
                    XAddOptions.maxlen(MAX_STREAM_LEN).approximateTrimming(true)
            );
        } catch (Exception ex) {
            metricsService.recordAnalyticsPublishFailure();
            log.warn("Failed to publish click event for shortCode={}: {}", event.shortCode(), ex.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private String truncate(String val, int maxLen) {
        if (val == null) {
            return "";
        }
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
