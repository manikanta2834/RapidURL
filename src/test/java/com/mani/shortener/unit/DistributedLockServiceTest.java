package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mani.shortener.service.DistributedLockService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class DistributedLockServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void acquiresLockWhenRedisReturnsTrueAndSkipsWhenHeld() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        Duration ttl = Duration.ofMinutes(5);
        when(valueOps.setIfAbsent(eq("lock:test"), anyString(), eq(ttl)))
                .thenReturn(Boolean.TRUE)
                .thenReturn(Boolean.FALSE);

        DistributedLockService lockService = new DistributedLockService(redis);
        assertThat(lockService.tryAcquire("lock:test", ttl)).isTrue();
        assertThat(lockService.tryAcquire("lock:test", ttl)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackGracefullyWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(eq("lock:test"), anyString(), eq(Duration.ofMinutes(5))))
                .thenThrow(new RedisConnectionFailureException("Redis down"));

        DistributedLockService lockService = new DistributedLockService(redis);
        assertThat(lockService.tryAcquire("lock:test", Duration.ofMinutes(5))).isTrue();
    }

    @Test
    void rejectsBlankKeyOrNonPositiveTtl() {
        DistributedLockService lockService = DistributedLockService.noop();
        assertThat(lockService.tryAcquire("", Duration.ofMinutes(1))).isFalse();
        assertThat(lockService.tryAcquire("lock:test", Duration.ZERO)).isFalse();
        assertThat(lockService.tryAcquire("lock:test", Duration.ofSeconds(-5))).isFalse();
    }
}
