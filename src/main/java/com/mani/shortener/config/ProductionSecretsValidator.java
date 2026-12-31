package com.mani.shortener.config;

import com.mani.shortener.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Enforces strong, non-default secrets and secure cookie settings when the {@code prod} profile is active.
 */
@Component
public class ProductionSecretsValidator {

    private static final Set<String> FORBIDDEN_SALTS = Set.of("local-dev-salt", "change_me_random_salt");
    private static final Set<String> FORBIDDEN_DB_PASSWORDS = Set.of("change_me", "shortener", "postgres", "password");
    private static final Set<String> FORBIDDEN_REDIS_PASSWORDS = Set.of(
            "change_me", "change_me_redis_password", "local_dev_redis_password", "redis", "password");
    private static final String PLACEHOLDER_JWT = "replace_with_a_random_secret_at_least_32_characters_long";

    public ProductionSecretsValidator(
            Environment environment,
            JwtProperties jwtProperties,
            @Value("${app.analytics.ip-hash-salt:}") String ipHashSalt,
            @Value("${spring.datasource.password:}") String dbPassword,
            @Value("${spring.data.redis.password:}") String redisPassword) {

        boolean isProd = environment != null && Arrays.stream(environment.getActiveProfiles())
                .anyMatch("prod"::equalsIgnoreCase);
        if (!isProd) {
            return;
        }

        String jwtSecret = jwtProperties.jwtSecret() == null ? "" : jwtProperties.jwtSecret().trim();
        if (jwtSecret.isEmpty()
                || PLACEHOLDER_JWT.equals(jwtSecret)
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32
                || jwtSecret.chars().distinct().count() < 8) {
            throw new IllegalStateException(
                    "Production requires a high-entropy, non-placeholder JWT_SECRET (>= 32 bytes, >= 8 distinct chars)");
        }

        if (!jwtProperties.cookieSecure()) {
            throw new IllegalStateException("Production requires AUTH_COOKIE_SECURE=true");
        }

        if (ipHashSalt == null || ipHashSalt.trim().length() < 16
                || FORBIDDEN_SALTS.contains(ipHashSalt.trim().toLowerCase())) {
            throw new IllegalStateException("Production requires a strong, non-default ANALYTICS_IP_HASH_SALT (>= 16 chars)");
        }

        if (dbPassword == null || dbPassword.trim().length() < 12
                || FORBIDDEN_DB_PASSWORDS.contains(dbPassword.trim().toLowerCase())) {
            throw new IllegalStateException("Production requires a strong, non-default POSTGRES_PASSWORD (>= 12 chars)");
        }

        if (redisPassword == null || redisPassword.trim().length() < 12
                || FORBIDDEN_REDIS_PASSWORDS.contains(redisPassword.trim().toLowerCase())) {
            throw new IllegalStateException("Production requires a strong, non-default REDIS_PASSWORD (>= 12 chars)");
        }
    }
}
