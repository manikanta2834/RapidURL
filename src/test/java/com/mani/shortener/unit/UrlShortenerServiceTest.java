package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mani.shortener.cache.UrlCacheService;
import com.mani.shortener.cache.UrlCacheService.LookupResult;
import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.dto.ShortenRequest;
import com.mani.shortener.dto.ShortenResponse;
import com.mani.shortener.exception.CodeConflictException;
import com.mani.shortener.exception.UrlExpiredException;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.id.IdGenerator;
import com.mani.shortener.monitoring.MetricsService;
import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.security.UrlSafetyService;
import com.mani.shortener.service.ReservedCodeValidator;
import com.mani.shortener.service.UrlShortenerService;
import com.mani.shortener.service.UrlValidationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class UrlShortenerServiceTest {

    private UrlMappingRepository repository;
    private IdGenerator idGenerator;
    private UrlCacheService cacheService;
    private Clock clock;
    private UrlShortenerService service;

    @BeforeEach
    void setUp() {
        repository = mock(UrlMappingRepository.class);
        idGenerator = mock(IdGenerator.class);
        cacheService = mock(UrlCacheService.class);
        when(cacheService.get(any())).thenReturn(new LookupResult.Miss());
        clock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC);
        UrlSafetyService safetyService = mock(UrlSafetyService.class);
        service = new UrlShortenerService(
                repository,
                idGenerator,
                new UrlValidationService(),
                new ReservedCodeValidator(),
                safetyService,
                cacheService,
                new MetricsService(new SimpleMeterRegistry()),
                "http://localhost:8080/",
                clock
        );
    }

    @Test
    void shortenShouldPersistAndReturnShortenResponse() {
        when(idGenerator.nextId()).thenReturn(100_000_000L);
        when(repository.saveAndFlush(any(UrlMapping.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortenResponse res = service.shorten(new ShortenRequest("https://example.com/abc", 7L));

        assertThat(res.code()).isEqualTo("6LAze");
        assertThat(res.shortUrl()).isEqualTo("http://localhost:8080/6LAze");
        assertThat(res.originalUrl()).isEqualTo("https://example.com/abc");
        assertThat(res.createdAt()).isEqualTo(Instant.parse("2026-12-18T00:00:00Z"));
        assertThat(res.expiresAt()).isEqualTo(Instant.parse("2026-12-25T00:00:00Z"));
    }

    @Test
    void shortenShouldThrowCodeConflictOnDuplicateConstraintViolation() {
        when(idGenerator.nextId()).thenReturn(100_000_000L);
        when(repository.saveAndFlush(any(UrlMapping.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> service.shorten(new ShortenRequest("https://example.com", null)))
                .isInstanceOf(CodeConflictException.class);
    }

    @Test
    void resolveShouldReturnFromCacheWithoutHittingDatabase() {
        when(cacheService.get("6LAze")).thenReturn(
                new LookupResult.Hit("https://example.com", clock.instant().plusSeconds(60)));

        assertThat(service.resolve("6LAze")).isEqualTo("https://example.com");
        verify(repository, never()).findByCode(any());
    }

    @Test
    void resolveShouldPopulateCacheOnMiss() {
        UrlMapping mapping = new UrlMapping(
                100_000_000L,
                "6LAze",
                "https://example.com",
                clock.instant().minusSeconds(60),
                clock.instant().plusSeconds(60)
        );
        when(repository.findByCode("6LAze")).thenReturn(Optional.of(mapping));

        assertThat(service.resolve("6LAze")).isEqualTo("https://example.com");
        verify(cacheService).put("6LAze", "https://example.com", mapping.getExpiresAt());
    }

    @Test
    void resolveShouldCacheNegativeAndThrowNotFoundWhenMissing() {
        when(repository.findByCode("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve("missing"))
                .isInstanceOf(UrlNotFoundException.class);
        verify(cacheService).putNegative("missing");
    }

    @Test
    void resolveShouldThrowGoneWhenExpired() {
        UrlMapping expired = new UrlMapping(
                100_000_000L,
                "6LAze",
                "https://example.com",
                clock.instant().minusSeconds(120),
                clock.instant().minusSeconds(1)
        );
        when(repository.findByCode("6LAze")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.resolve("6LAze"))
                .isInstanceOf(UrlExpiredException.class);
        verify(cacheService, never()).put(any(), any(), any());
    }

    @Test
    void shortenShouldSupportCustomAliasAndCategory() {
        when(idGenerator.nextId()).thenReturn(100_000_001L);
        when(repository.saveAndFlush(any(UrlMapping.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortenResponse res = service.shorten(new ShortenRequest(
                "https://github.com/manikanta2834", 7L, "gh-mani", "Developer"));

        assertThat(res.code()).isEqualTo("gh-mani");
        assertThat(res.shortUrl()).isEqualTo("http://localhost:8080/gh-mani");
        assertThat(res.customAlias()).isTrue();
        assertThat(res.category()).isEqualTo("Developer");
    }
}
