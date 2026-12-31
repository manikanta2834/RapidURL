package com.mani.shortener.service;

import com.mani.shortener.cache.UrlCacheService;
import com.mani.shortener.cache.UrlCacheService.LookupResult;
import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.dto.PagedLinksResponse;
import com.mani.shortener.dto.ShortenRequest;
import com.mani.shortener.dto.ShortenResponse;
import com.mani.shortener.exception.CodeConflictException;
import com.mani.shortener.exception.UrlExpiredException;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.id.Base62Encoder;
import com.mani.shortener.id.IdGenerator;
import com.mani.shortener.monitoring.MetricsService;
import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.UrlOwnershipGuard;
import com.mani.shortener.security.UrlSafetyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Core service for creating, resolving (with Redis cache-aside), and deleting shortened URLs.
 */
@Service
public class UrlShortenerService {

    private final UrlMappingRepository repository;
    private final IdGenerator idGenerator;
    private final UrlValidationService validationService;
    private final ReservedCodeValidator reservedCodeValidator;
    private final UrlSafetyService safetyService;
    private final UrlCacheService cacheService;
    private final MetricsService metricsService;
    private final String baseUrl;
    private final Clock clock;
    private final ConcurrentHashMap<String, Object> missLocks = new ConcurrentHashMap<>();

    public UrlShortenerService(
            UrlMappingRepository repository,
            IdGenerator idGenerator,
            UrlValidationService validationService,
            ReservedCodeValidator reservedCodeValidator,
            UrlSafetyService safetyService,
            UrlCacheService cacheService,
            MetricsService metricsService,
            @Value("${app.base-url}") String baseUrl,
            Clock clock) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.validationService = validationService;
        this.reservedCodeValidator = reservedCodeValidator;
        this.safetyService = safetyService;
        this.cacheService = cacheService;
        this.metricsService = metricsService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.clock = clock;
    }

    @Transactional
    public ShortenResponse shorten(ShortenRequest request) {
        return shorten(request, null);
    }

    @Transactional
    public ShortenResponse shorten(ShortenRequest request, UUID userId) {
        String normalizedUrl = validationService.validateAndNormalize(request.longUrl());
        safetyService.checkSafe(normalizedUrl);
        Instant now = clock.instant();
        Instant expiresAt = request.ttlDays() != null
                ? now.plus(Duration.ofDays(request.ttlDays()))
                : null;

        boolean isCustom = request.customAlias() != null && !request.customAlias().isBlank();
        String code;
        if (isCustom) {
            code = request.customAlias().trim();
            reservedCodeValidator.validateNotReserved(code);
        } else {
            code = null;
        }

        long id = idGenerator.nextId();
        if (!isCustom) {
            code = Base62Encoder.encode(id);
        }

        String category = (request.category() != null && !request.category().isBlank())
                ? request.category().trim()
                : null;

        UrlMapping mapping = new UrlMapping(id, code, normalizedUrl, now, expiresAt, isCustom, category, userId);
        try {
            repository.saveAndFlush(mapping);
        } catch (DataIntegrityViolationException ex) {
            throw new CodeConflictException("Short code already in use: " + code, ex);
        }

        cacheService.evict(code);
        metricsService.recordCreate();

        return new ShortenResponse(
                code,
                baseUrl + "/" + code,
                normalizedUrl,
                now,
                expiresAt,
                isCustom,
                category
        );
    }

    /**
     * Resolves a short code using cache-aside with per-key single-flight stampede protection.
     * Intentionally non-transactional so cache hits never acquire a PostgreSQL connection.
     */
    public String resolve(String code) {
        LookupResult initial = cacheService.get(code);
        String resolved = handleCacheLookup(code, initial);
        if (resolved != null) {
            return resolved;
        }

        Object lock = missLocks.computeIfAbsent(code, k -> new Object());
        try {
            synchronized (lock) {
                LookupResult recheck = cacheService.get(code);
                String fromRecheck = handleCacheLookup(code, recheck);
                if (fromRecheck != null) {
                    return fromRecheck;
                }

                UrlMapping mapping = repository.findByCode(code)
                        .orElseGet(() -> {
                            cacheService.putNegative(code);
                            throw new UrlNotFoundException(code);
                        });

                if (mapping.isExpired(clock.instant())) {
                    cacheService.evict(code);
                    throw new UrlExpiredException(code);
                }

                cacheService.put(code, mapping.getLongUrl(), mapping.getExpiresAt());
                metricsService.recordCacheMiss();
                metricsService.recordRedirect();
                return mapping.getLongUrl();
            }
        } finally {
            missLocks.remove(code, lock);
        }
    }

    @Transactional
    public void delete(String code) {
        long deleted = repository.deleteByCode(code);
        if (deleted == 0) {
            throw new UrlNotFoundException(code);
        }
        cacheService.evict(code);
    }

    @Transactional
    public void delete(String code, AuthenticatedUser user) {
        if (user == null) {
            throw new AccessDeniedException("Authentication required");
        }
        UrlMapping mapping = repository.findByCode(code)
                .orElseThrow(() -> new UrlNotFoundException(code));
        UrlOwnershipGuard.assertOwnerOrAdmin(mapping, user);
        repository.delete(mapping);
        cacheService.evict(code);
    }

    @Transactional(readOnly = true)
    public PagedLinksResponse listByUser(UUID userId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Page<UrlMapping> result = repository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(safePage, safeSize));
        List<ShortenResponse> items = result.getContent().stream()
                .map(m -> new ShortenResponse(
                        m.getCode(),
                        baseUrl + "/" + m.getCode(),
                        m.getLongUrl(),
                        m.getCreatedAt(),
                        m.getExpiresAt(),
                        m.isCustomAlias(),
                        m.getCategory()
                ))
                .toList();
        return new PagedLinksResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private String handleCacheLookup(String code, LookupResult result) {
        if (result instanceof LookupResult.Hit hit) {
            if (hit.expiresAt() != null && !hit.expiresAt().isAfter(clock.instant())) {
                cacheService.evict(code);
                throw new UrlExpiredException(code);
            }
            metricsService.recordCacheHit();
            metricsService.recordRedirect();
            return hit.longUrl();
        }
        if (result instanceof LookupResult.NegativeHit) {
            metricsService.recordCacheNegativeHit();
            throw new UrlNotFoundException(code);
        }
        return null;
    }
}
