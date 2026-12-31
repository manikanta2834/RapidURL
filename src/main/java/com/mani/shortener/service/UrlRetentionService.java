package com.mani.shortener.service;

import com.mani.shortener.repository.UrlMappingRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically purges expired URL mappings after a configurable retention grace period.
 */
@Service
public class UrlRetentionService {

    private static final Logger log = LoggerFactory.getLogger(UrlRetentionService.class);
    private static final String LOCK_KEY = "lock:retention:purge";
    private static final Duration LOCK_TTL = Duration.ofMinutes(5);

    private final UrlMappingRepository repository;
    private final Clock clock;
    private final long graceDays;
    private final DistributedLockService lockService;

    public UrlRetentionService(
            UrlMappingRepository repository,
            Clock clock,
            long graceDays) {
        this(repository, clock, graceDays, DistributedLockService.noop());
    }

    @Autowired
    public UrlRetentionService(
            UrlMappingRepository repository,
            Clock clock,
            @Value("${app.retention.expired-grace-days:30}") long graceDays,
            DistributedLockService lockService) {
        this.repository = repository;
        this.clock = clock;
        this.graceDays = Math.max(1, graceDays);
        this.lockService = lockService != null ? lockService : DistributedLockService.noop();
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public int purgeExpiredLinks() {
        if (!lockService.tryAcquire(LOCK_KEY, LOCK_TTL)) {
            return 0;
        }
        Instant cutoff = clock.instant().minus(Duration.ofDays(graceDays));
        int deleted = repository.deleteExpiredBefore(cutoff);
        if (deleted > 0) {
            log.info("Purged {} expired URL mappings older than {} days", deleted, graceDays);
        }
        return deleted;
    }
}
