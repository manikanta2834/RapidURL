package com.mani.shortener.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.domain.RefreshToken;
import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.repository.RefreshTokenRepository;
import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.repository.UserRepository;
import com.redis.testcontainers.RedisContainer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies Flyway V6 migration, user/refresh-token repositories, and url_mappings ownership.
 * Automatically skipped when Docker daemon is unavailable.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers(disabledWithoutDocker = true)
class AuthSchemaIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("shortener")
            .withUsername("shortener")
            .withPassword("testpass");

    @Container
    static RedisContainer redis = new RedisContainer("redis:7-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UrlMappingRepository urlMappingRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void shouldPersistUsersRefreshTokensAndOwnedUrlMappings() {
        Instant now = Instant.now();
        UUID userId = UUID.randomUUID();
        User user = userRepository.saveAndFlush(
                new User(userId, "Alice@Example.com", "$2a$12$hashed", "Alice", UserRole.USER, now)
        );

        assertThat(userRepository.findByEmailIgnoreCase("ALICE@EXAMPLE.COM")).isPresent();
        assertThat(userRepository.existsByEmailIgnoreCase("alice@example.com")).isTrue();

        // Duplicate email (even with different case) must fail unique constraint
        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User(UUID.randomUUID(), "ALICE@example.com", "$2a$12$other", "Alice 2", UserRole.USER, now)
        )).isInstanceOf(DataIntegrityViolationException.class);

        UUID family = UUID.randomUUID();
        String hash1 = "1".repeat(64);
        String hash2 = "2".repeat(64);
        refreshTokenRepository.saveAndFlush(new RefreshToken(
                UUID.randomUUID(), user.getId(), family, hash1, now.plus(7, ChronoUnit.DAYS), null, now
        ));
        refreshTokenRepository.saveAndFlush(new RefreshToken(
                UUID.randomUUID(), user.getId(), family, hash2, now.plus(7, ChronoUnit.DAYS), null, now
        ));

        assertThat(refreshTokenRepository.findByTokenHash(hash1)).isPresent();
        Integer revokedCount = transactionTemplate.execute(
                status -> refreshTokenRepository.revokeFamily(family, now)
        );
        assertThat(revokedCount).isEqualTo(2);
        assertThat(refreshTokenRepository.findByTokenHash(hash1))
                .get()
                .satisfies(rt -> assertThat(rt.isRevoked()).isTrue());

        urlMappingRepository.saveAndFlush(new UrlMapping(
                9001L, "own1", "https://example.com/1", now.minusSeconds(10), null, false, null, userId
        ));
        urlMappingRepository.saveAndFlush(new UrlMapping(
                9002L, "own2", "https://example.com/2", now, null, false, null, userId
        ));

        Page<UrlMapping> page = urlMappingRepository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent().get(0).getCode()).isEqualTo("own2");
    }
}
