package com.mani.shortener.service;

import com.mani.shortener.repository.UrlMappingRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private final UrlMappingRepository repository;
    private final Clock clock;
    private final long graceDays;

    public UrlRetentionService(
            UrlMappingRepository repository,
            Clock clock,
            @Value("${app.retention.expired-grace-days:30}") long graceDays) {
        this.repository = repository;
        this.clock = clock;
        this.graceDays = Math.max(1, graceDays);
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public int purgeExpiredLinks() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(graceDays));
        int deleted = repository.deleteExpiredBefore(cutoff);
        if (deleted > 0) {
            log.info("Purged {} expired URL mappings older than {} days", deleted, graceDays);
        }
        return deleted;
    }
}
