package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mani.shortener.id.Base62Encoder;
import com.mani.shortener.id.IdGenerator;
import com.mani.shortener.id.RedisSequenceIdGenerator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisSequenceIdGeneratorTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnRedisSequenceIdWhenAvailable() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        IdGenerator fallback = mock(IdGenerator.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any())).thenReturn(100_000_000L);

        RedisSequenceIdGenerator generator = new RedisSequenceIdGenerator(redisTemplate, fallback, 100_000_000L);
        assertThat(generator.nextId()).isEqualTo(100_000_000L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToDatabaseSequenceWhenRedisFails() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        IdGenerator fallback = mock(IdGenerator.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new DataAccessResourceFailureException("Redis connection refused"));
        when(fallback.nextId()).thenReturn(1_000_000_000L);

        RedisSequenceIdGenerator generator = new RedisSequenceIdGenerator(redisTemplate, fallback, 100_000_000L);
        assertThat(generator.nextId()).isEqualTo(1_000_000_000L);
        verify(fallback).nextId();
    }

    @Test
    void shouldProduceUniqueCodesUnderConcurrentAccess() throws InterruptedException {
        AtomicLong counter = new AtomicLong(100_000_000L);
        StringRedisTemplate fastStub = new StringRedisTemplate() {
            @Override
            public <T> T execute(RedisScript<T> script, java.util.List<String> keys, Object... args) {
                @SuppressWarnings("unchecked")
                T result = (T) Long.valueOf(counter.getAndIncrement());
                return result;
            }
        };
        IdGenerator fallback = () -> 1_000_000_000L;

        RedisSequenceIdGenerator generator = new RedisSequenceIdGenerator(fastStub, fallback, 100_000_000L);
        int threads = 16;
        int perThread = 500;
        Set<String> codes = ConcurrentHashMap.newKeySet();
        CountDownLatch latch = new CountDownLatch(threads);

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    try {
                        for (int i = 0; i < perThread; i++) {
                            codes.add(Base62Encoder.encode(generator.nextId()));
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }
            latch.await();
        }

        assertThat(codes).hasSize(threads * perThread);
    }
}
