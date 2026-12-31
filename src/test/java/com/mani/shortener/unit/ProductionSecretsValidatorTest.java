package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.config.ProductionSecretsValidator;
import com.mani.shortener.security.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionSecretsValidatorTest {

    private static final String STRONG_JWT = "a-very-strong-random-production-secret-32+";
    private static final String STRONG_SALT = "prod-random-salt-9f3a2c1b";
    private static final String STRONG_DB_PASS = "StrongProdDbPass!99";
    private static final String STRONG_REDIS_PASS = "StrongProdRedis!99";

    @Test
    void allowsDevDefaultsWhenProdProfileIsInactive() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("docker");

        assertThatCode(() -> new ProductionSecretsValidator(
                devEnv,
                new JwtProperties("", 15, 7, false),
                "local-dev-salt",
                "shortener",
                ""
        )).doesNotThrowAnyException();
    }

    @Test
    void rejectsWeakOrDefaultSecretsInProdProfile() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("docker", "prod");

        // Weak JWT (too short or low entropy)
        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties("too-short", 15, 7, true), STRONG_SALT, STRONG_DB_PASS, STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties("a".repeat(32), 15, 7, true), STRONG_SALT, STRONG_DB_PASS, STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        // Insecure cookie flag
        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, false), STRONG_SALT, STRONG_DB_PASS, STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        // Default IP salt
        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), "local-dev-salt", STRONG_DB_PASS, STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        // Weak or too-short DB password
        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), STRONG_SALT, "change_me", STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), STRONG_SALT, "2834", STRONG_REDIS_PASS
        )).isInstanceOf(IllegalStateException.class);

        // Weak or default Redis password
        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), STRONG_SALT, STRONG_DB_PASS, "local_dev_redis_password"
        )).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), STRONG_SALT, STRONG_DB_PASS, "short"
        )).isInstanceOf(IllegalStateException.class);

        // All strong -> succeeds
        assertThatCode(() -> new ProductionSecretsValidator(
                prodEnv, new JwtProperties(STRONG_JWT, 15, 7, true), STRONG_SALT, STRONG_DB_PASS, STRONG_REDIS_PASS
        )).doesNotThrowAnyException();
    }
}
