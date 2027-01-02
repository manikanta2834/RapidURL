package com.mani.shortener.repository;

import com.mani.shortener.domain.UrlMapping;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UrlMappingRepository extends JpaRepository<UrlMapping, Long> {

    Optional<UrlMapping> findByCode(String code);

    long deleteByCode(String code);

    Page<UrlMapping> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UrlMapping u WHERE u.expiresAt IS NOT NULL AND u.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);

    @Query(
            value = "SELECT short_code, COALESCE(SUM(click_count), 0) FROM daily_click_stats "
                    + "WHERE short_code IN (:codes) GROUP BY short_code",
            nativeQuery = true
    )
    List<Object[]> sumClicksByShortCodes(@Param("codes") List<String> codes);
}
