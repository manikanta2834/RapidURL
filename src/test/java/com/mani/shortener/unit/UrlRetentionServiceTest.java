package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.service.DistributedLockService;
import com.mani.shortener.service.UrlRetentionService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UrlRetentionServiceTest {

    @Test
    void purgesExpiredLinksOlderThanConfiguredGraceDays() {
        UrlMappingRepository repo = mock(UrlMappingRepository.class);
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        Instant expectedCutoff = now.minus(Duration.ofDays(30));

        when(repo.deleteExpiredBefore(expectedCutoff)).thenReturn(4);

        UrlRetentionService service = new UrlRetentionService(repo, clock, 30);
        int deleted = service.purgeExpiredLinks();

        assertThat(deleted).isEqualTo(4);
        verify(repo).deleteExpiredBefore(expectedCutoff);
    }

    @Test
    void skipsPurgeWhenDistributedLockIsHeldByAnotherInstance() {
        UrlMappingRepository repo = mock(UrlMappingRepository.class);
        DistributedLockService lockService = mock(DistributedLockService.class);
        when(lockService.tryAcquire(eq("lock:retention:purge"), any())).thenReturn(false);

        UrlRetentionService service = new UrlRetentionService(
                repo,
                Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC),
                30,
                lockService
        );
        int deleted = service.purgeExpiredLinks();

        assertThat(deleted).isZero();
        verify(repo, never()).deleteExpiredBefore(any());
    }
}
