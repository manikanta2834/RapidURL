package com.mani.shortener.worker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class StreamConsumerServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldProcessValidBatchAndAcknowledge() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        StreamOperations<String, Object, Object> streamOps = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(streamOps);

        ClickEventRepository repo = mock(ClickEventRepository.class);
        StreamConsumerService consumer = new StreamConsumerService(
                redis, repo, new SimpleMeterRegistry(),
                "stream:clicks", "analytics-group", "stream:clicks:dlq",
                100, 100, 30000, 3
        );

        MapRecord<String, Object, Object> record = MapRecord.<String, Object, Object>create(
                "stream:clicks",
                Map.of(
                        "eventId", UUID.randomUUID().toString(),
                        "shortCode", "6LAze",
                        "timestamp", "2026-12-18T00:00:00Z",
                        "ipHash", "abc123",
                        "userAgent", "JUnit",
                        "referrer", ""
                )
        ).withId(RecordId.of("1700000000000-0"));

        consumer.processBatch(List.of(record));

        verify(repo).saveBatchIdempotently(anyList());
        verify(streamOps).acknowledge(eq("stream:clicks"), eq("analytics-group"), any(RecordId[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRouteMalformedRecordToDeadLetterAndAcknowledge() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        StreamOperations<String, Object, Object> streamOps = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(streamOps);

        ClickEventRepository repo = mock(ClickEventRepository.class);
        StreamConsumerService consumer = new StreamConsumerService(
                redis, repo, new SimpleMeterRegistry(),
                "stream:clicks", "analytics-group", "stream:clicks:dlq",
                100, 100, 30000, 3
        );

        MapRecord<String, Object, Object> malformed = MapRecord.<String, Object, Object>create(
                "stream:clicks",
                Map.of("shortCode", "6LAze")
        ).withId(RecordId.of("1700000000001-0"));

        consumer.processBatch(List.of(malformed));

        verify(repo).saveDeadLetter(any(), eq("1700000000001-0"), any(), any());
        verify(streamOps).acknowledge(eq("stream:clicks"), eq("analytics-group"), any(RecordId[].class));
    }
}
