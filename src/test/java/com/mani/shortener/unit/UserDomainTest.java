package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.mani.shortener.domain.RefreshToken;
import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserDomainTest {

    @Test
    void refreshTokenTracksRevocationAndExpiration() {
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        RefreshToken token = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "a".repeat(64),
                now.plus(7, ChronoUnit.DAYS),
                null,
                now
        );

        assertThat(token.isRevoked()).isFalse();
        assertThat(token.isExpired(now)).isFalse();
        assertThat(token.isExpired(now.plus(7, ChronoUnit.DAYS))).isTrue();

        token.revoke(now.plusSeconds(10));
        assertThat(token.isRevoked()).isTrue();
        assertThat(token.getRevokedAt()).isEqualTo(now.plusSeconds(10));

        // Second revoke does not overwrite original timestamp
        token.revoke(now.plusSeconds(99));
        assertThat(token.getRevokedAt()).isEqualTo(now.plusSeconds(10));
    }

    @Test
    void urlMappingPreservesNullableUserOwnership() {
        Instant now = Instant.now();
        UrlMapping guest = new UrlMapping(1L, "abc", "https://example.com", now, null);
        assertThat(guest.getUserId()).isNull();

        UUID ownerId = UUID.randomUUID();
        UrlMapping owned = new UrlMapping(2L, "def", "https://example.com", now, null, true, "Tech", ownerId);
        assertThat(owned.getUserId()).isEqualTo(ownerId);
        assertThat(owned.isCustomAlias()).isTrue();
        assertThat(owned.getCategory()).isEqualTo("Tech");
    }

    @Test
    void userExposesExpectedFields() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        User user = new User(id, "  Dev@Example.COM ", "$2a$12$hash", "  Dev User  ", UserRole.USER, now);

        assertThat(user.getId()).isEqualTo(id);
        assertThat(user.getEmail()).isEqualTo("dev@example.com");
        assertThat(user.getRole()).isEqualTo(UserRole.USER);
        assertThat(user.getDisplayName()).isEqualTo("Dev User");
    }
}
