package com.mani.shortener.worker;

import com.mani.shortener.worker.ClickEventRepository.ParsedClickEvent;
import com.mani.shortener.worker.ClickEventRepository.TriggeredWebhook;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Redis Streams consumer group worker with batch processing, retry/backoff,
 * pending-message recovery, DLQ routing, and graceful shutdown.
 */
@Service
public class StreamConsumerService {

    private static final Logger log = LoggerFactory.getLogger(StreamConsumerService.class);

    private final StringRedisTemplate redisTemplate;
    private final ClickEventRepository repository;
    private final String streamKey;
    private final String consumerGroup;
    private final String dlqStreamKey;
    private final String consumerName;
    private final int batchSize;
    private final long pollBlockMs;
    private final long pendingIdleMs;
    private final int maxRetries;
    private final WebhookDeliveryService webhookDeliveryService;

    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong pendingLagGauge = new AtomicLong(0);
    private final Counter processedCounter;
    private final Counter failureCounter;
    private final Counter dlqCounter;

    public StreamConsumerService(
            StringRedisTemplate redisTemplate,
            ClickEventRepository repository,
            MeterRegistry meterRegistry,
            String streamKey,
            String consumerGroup,
            String dlqStreamKey,
            int batchSize,
            long pollBlockMs,
            long pendingIdleMs,
            int maxRetries) {
        this(
                redisTemplate,
                repository,
                meterRegistry,
                streamKey,
                consumerGroup,
                dlqStreamKey,
                batchSize,
                pollBlockMs,
                pendingIdleMs,
                maxRetries,
                ""
        );
    }

    @Autowired
    public StreamConsumerService(
            StringRedisTemplate redisTemplate,
            ClickEventRepository repository,
            MeterRegistry meterRegistry,
            @Value("${worker.stream-key:stream:clicks}") String streamKey,
            @Value("${worker.consumer-group:analytics-group}") String consumerGroup,
            @Value("${worker.dlq-stream-key:stream:clicks:dlq}") String dlqStreamKey,
            @Value("${worker.batch-size:100}") int batchSize,
            @Value("${worker.poll-block-ms:2000}") long pollBlockMs,
            @Value("${worker.pending-idle-ms:30000}") long pendingIdleMs,
            @Value("${worker.max-retries:3}") int maxRetries,
            @Value("${worker.webhook-signing-secret:}") String webhookSigningSecret) {
        this.redisTemplate = redisTemplate;
        this.repository = repository;
        this.streamKey = streamKey;
        this.consumerGroup = consumerGroup;
        this.dlqStreamKey = dlqStreamKey;
        this.consumerName = "worker-" + UUID.randomUUID().toString().substring(0, 8);
        this.batchSize = batchSize;
        this.pollBlockMs = pollBlockMs;
        this.pendingIdleMs = pendingIdleMs;
        this.maxRetries = maxRetries;
        this.webhookDeliveryService = new WebhookDeliveryService(webhookSigningSecret);

        this.processedCounter = meterRegistry.counter("analytics.worker.processed");
        this.failureCounter = meterRegistry.counter("analytics.worker.failure");
        this.dlqCounter = meterRegistry.counter("analytics.worker.dlq");
        Gauge.builder("analytics.worker.lag", pendingLagGauge, AtomicLong::get)
                .description("Pending unacknowledged messages in Redis Streams consumer group")
                .register(meterRegistry);
    }

    @PostConstruct
    public void ensureConsumerGroup() {
        try {
            redisTemplate.opsForStream().createGroup(streamKey, ReadOffset.from("0"), consumerGroup);
            log.info("Created Redis Stream consumer group={} on stream={}", consumerGroup, streamKey);
        } catch (Exception ex) {
            log.debug("Consumer group initialization note (likely already exists): {}", ex.getMessage());
        }
    }

    @Scheduled(fixedDelay = 100)
    public void pollStream() {
        if (!running.get()) {
            return;
        }
        try {
            List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream().read(
                    Consumer.from(consumerGroup, consumerName),
                    StreamReadOptions.empty().count(batchSize).block(Duration.ofMillis(pollBlockMs)),
                    StreamOffset.create(streamKey, ReadOffset.lastConsumed())
            );
            if (records != null && !records.isEmpty()) {
                processBatch(records);
            }
        } catch (Exception ex) {
            failureCounter.increment();
            log.warn("Error polling Redis stream={}: {}", streamKey, ex.getMessage());
        }
    }

    @Scheduled(fixedDelay = 15000)
    public void recoverPendingMessages() {
        if (!running.get()) {
            return;
        }
        try {
            PendingMessages pending = redisTemplate.opsForStream()
                    .pending(streamKey, consumerGroup, Range.unbounded(), batchSize);
            if (pending == null) {
                pendingLagGauge.set(0);
                return;
            }
            pendingLagGauge.set(pending.size());

            List<RecordId> toClaim = new ArrayList<>();
            for (PendingMessage msg : pending) {
                if (msg.getElapsedTimeSinceLastDelivery().toMillis() >= pendingIdleMs) {
                    toClaim.add(msg.getId());
                }
            }
            if (!toClaim.isEmpty()) {
                List<MapRecord<String, Object, Object>> claimed = redisTemplate.opsForStream()
                        .claim(streamKey, consumerGroup, consumerName, Duration.ofMillis(pendingIdleMs),
                                toClaim.toArray(new RecordId[0]));
                if (claimed != null && !claimed.isEmpty()) {
                    log.info("Recovered {} pending click events", claimed.size());
                    processBatch(claimed);
                }
            }
        } catch (Exception ex) {
            log.warn("Error recovering pending messages: {}", ex.getMessage());
        }
    }

    void processBatch(List<MapRecord<String, Object, Object>> records) {
        List<ParsedClickEvent> validEvents = new ArrayList<>();
        List<MapRecord<String, Object, Object>> validRawRecords = new ArrayList<>();
        List<RecordId> ackIds = new ArrayList<>();

        for (MapRecord<String, Object, Object> record : records) {
            try {
                validEvents.add(parseRecord(record));
                validRawRecords.add(record);
                ackIds.add(record.getId());
            } catch (Exception ex) {
                sendToDeadLetter(record, ex.getMessage());
                ackIds.add(record.getId());
            }
        }

        if (!validEvents.isEmpty()) {
            saveWithRetry(validEvents, validRawRecords);
        }

        if (!ackIds.isEmpty()) {
            redisTemplate.opsForStream().acknowledge(streamKey, consumerGroup, ackIds.toArray(new RecordId[0]));
        }
    }

    private void saveWithRetry(List<ParsedClickEvent> validEvents, List<MapRecord<String, Object, Object>> rawRecords) {
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                repository.saveBatchIdempotently(validEvents);
                processedCounter.increment(validEvents.size());
                dispatchWebhooks(validEvents);
                return;
            } catch (Exception ex) {
                failureCounter.increment();
                log.warn("Batch save attempt {}/{} failed: {}", attempt, maxRetries, ex.getMessage());
                if (attempt == maxRetries) {
                    for (MapRecord<String, Object, Object> record : rawRecords) {
                        sendToDeadLetter(record, "Max retries exceeded: " + ex.getMessage());
                    }
                    return;
                }
                sleepBackoff(attempt * 250L);
            }
        }
    }

    private void dispatchWebhooks(List<ParsedClickEvent> events) {
        try {
            List<String> codes = events.stream().map(ParsedClickEvent::shortCode).distinct().toList();
            List<TriggeredWebhook> triggered = repository.claimTriggeredWebhooks(codes);
            if (triggered.isEmpty()) {
                return;
            }
            for (TriggeredWebhook wh : triggered) {
                try {
                    webhookDeliveryService.deliver(
                            wh.webhookUrl(),
                            wh.shortCode(),
                            wh.totalClicks(),
                            wh.thresholdClicks()
                    );
                    log.info("Dispatched spike webhook for shortCode={} totalClicks={}", wh.shortCode(), wh.totalClicks());
                } catch (Exception ex) {
                    log.warn("Failed to deliver spike webhook for shortCode={}: {}", wh.shortCode(), ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.warn("Webhook check skipped: {}", ex.getMessage());
        }
    }

    private void sendToDeadLetter(MapRecord<String, Object, Object> record, String error) {
        dlqCounter.increment();
        try {
            Map<Object, Object> raw = record.getValue();
            UUID eventId = safeParseUuid(raw.get("eventId"));
            repository.saveDeadLetter(eventId, record.getId().getValue(), raw.toString(), error);
            redisTemplate.opsForStream().add(MapRecord.create(dlqStreamKey, Map.of(
                    "recordId", record.getId().getValue(),
                    "payload", raw.toString(),
                    "error", error == null ? "unknown" : error
            )));
        } catch (Exception dlqEx) {
            log.error("Failed to persist dead-letter record id={}: {}", record.getId(), dlqEx.getMessage());
        }
    }

    private UUID safeParseUuid(Object rawId) {
        if (rawId == null) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(String.valueOf(rawId));
        } catch (IllegalArgumentException ex) {
            return UUID.randomUUID();
        }
    }

    private ParsedClickEvent parseRecord(MapRecord<String, Object, Object> record) {
        Map<Object, Object> v = record.getValue();
        UUID eventId = UUID.fromString(requireField(v, "eventId"));
        String shortCode = requireField(v, "shortCode");
        Instant timestamp = Instant.parse(requireField(v, "timestamp"));
        String ipHash = requireField(v, "ipHash");
        String userAgent = v.get("userAgent") != null ? String.valueOf(v.get("userAgent")) : "";
        String referrer = v.get("referrer") != null ? String.valueOf(v.get("referrer")) : "";
        String rawSource = v.get("source") != null ? String.valueOf(v.get("source")) : "direct";
        String source = "qr".equalsIgnoreCase(rawSource.trim()) ? "qr" : "direct";
        String rawCountry = v.get("country") != null ? String.valueOf(v.get("country")).trim() : "";
        String country = rawCountry.isEmpty() ? null : rawCountry.substring(0, Math.min(rawCountry.length(), 64));
        return new ParsedClickEvent(eventId, shortCode, timestamp, ipHash, userAgent, referrer, source, country);
    }

    private String requireField(Map<Object, Object> map, String key) {
        Object val = map.get(key);
        if (val == null || String.valueOf(val).isBlank()) {
            throw new IllegalArgumentException("Missing required field: " + key);
        }
        return String.valueOf(val);
    }

    private void sleepBackoff(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down analytics worker consumer={}", consumerName);
        running.set(false);
    }
}
