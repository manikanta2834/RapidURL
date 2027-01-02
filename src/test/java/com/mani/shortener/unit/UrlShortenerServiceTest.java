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

    @Test
    void deleteWithUserEnforcesOwnershipAndListByUserReturnsPagedLinks() {
        java.util.UUID ownerId = java.util.UUID.randomUUID();
        java.util.UUID otherId = java.util.UUID.randomUUID();
        com.mani.shortener.security.AuthenticatedUser owner =
                new com.mani.shortener.security.AuthenticatedUser(ownerId, "owner@example.com", com.mani.shortener.domain.UserRole.USER);
        com.mani.shortener.security.AuthenticatedUser other =
                new com.mani.shortener.security.AuthenticatedUser(otherId, "other@example.com", com.mani.shortener.domain.UserRole.USER);

        UrlMapping owned = new UrlMapping(
                100_000_002L, "own2", "https://example.com/owned", clock.instant(), null, false, null, ownerId);
        when(repository.findByCode("own2")).thenReturn(Optional.of(owned));

        assertThatThrownBy(() -> service.delete("own2", other))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        verify(repository, never()).delete(any());
        verify(cacheService, never()).evict("own2");

        service.delete("own2", owner);
        verify(repository).delete(owned);
        verify(cacheService).evict("own2");

        org.springframework.data.domain.Page<UrlMapping> page =
                new org.springframework.data.domain.PageImpl<>(java.util.List.of(owned));
        when(repository.findByUserIdOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(ownerId), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(page);

        var listed = service.listByUser(ownerId, -1, 200);
        assertThat(listed.totalElements()).isEqualTo(1);
        assertThat(listed.items().get(0).shortUrl()).isEqualTo("http://localhost:8080/own2");
    }

    @Test
    void shortenShouldRejectOwnShortLinks() {
        assertThatThrownBy(() -> service.shorten(new ShortenRequest("http://localhost:8080/6LAze", 7L)))
                .isInstanceOf(com.mani.shortener.exception.InvalidUrlException.class)
                .hasMessageContaining("own short links");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updateEnforcesOwnershipUpdatesDestinationAndEvictsCache() {
        java.util.UUID ownerId = java.util.UUID.randomUUID();
        java.util.UUID otherId = java.util.UUID.randomUUID();
        com.mani.shortener.security.AuthenticatedUser owner =
                new com.mani.shortener.security.AuthenticatedUser(ownerId, "owner@example.com", com.mani.shortener.domain.UserRole.USER);
        com.mani.shortener.security.AuthenticatedUser other =
                new com.mani.shortener.security.AuthenticatedUser(otherId, "other@example.com", com.mani.shortener.domain.UserRole.USER);

        UrlMapping owned = new UrlMapping(
                100_000_003L, "edit1", "https://example.com/old", clock.instant(), null, false, null, ownerId);
        when(repository.findByCode("edit1")).thenReturn(Optional.of(owned));

        assertThatThrownBy(() -> service.update("edit1", new com.mani.shortener.dto.UpdateUrlRequest("https://example.com/new", 30L), other))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        verify(cacheService, never()).evict("edit1");

        when(repository.saveAndFlush(any(UrlMapping.class))).thenAnswer(inv -> inv.getArgument(0));
        ShortenResponse updated = service.update(
                "edit1",
                new com.mani.shortener.dto.UpdateUrlRequest("https://example.com/new", 30L),
                owner);

        assertThat(updated.code()).isEqualTo("edit1");
        assertThat(updated.originalUrl()).isEqualTo("https://example.com/new");
        assertThat(updated.expiresAt()).isEqualTo(clock.instant().plusSeconds(30L * 86400L));
        verify(cacheService).evict("edit1");
    }
}
