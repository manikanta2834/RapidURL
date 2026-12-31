package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.repository.UrlMappingRepository;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.UrlOwnershipGuard;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class UrlOwnershipGuardTest {

    private UrlMappingRepository repository;
    private UrlOwnershipGuard guard;

    @BeforeEach
    void setUp() {
        repository = mock(UrlMappingRepository.class);
        guard = new UrlOwnershipGuard(repository);
    }

    @Test
    void allowsOwnerAndAdminAndRejectsOtherUsersOrAnonymousLinks() {
        UUID ownerId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        AuthenticatedUser owner = new AuthenticatedUser(ownerId, "owner@example.com", UserRole.USER);
        AuthenticatedUser other = new AuthenticatedUser(otherId, "other@example.com", UserRole.USER);
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@example.com", UserRole.ADMIN);

        UrlMapping owned = new UrlMapping(1L, "own1", "https://example.com", Instant.now(), null, false, null, ownerId);
        when(repository.findByCode("own1")).thenReturn(Optional.of(owned));

        assertThat(guard.requireOwnerOrAdmin("own1", owner)).isSameAs(owned);
        assertThat(guard.requireOwnerOrAdmin("own1", admin)).isSameAs(owned);
        assertThatThrownBy(() -> guard.requireOwnerOrAdmin("own1", other))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> guard.requireOwnerOrAdmin("own1", null))
                .isInstanceOf(AccessDeniedException.class);

        UrlMapping guestLink = new UrlMapping(2L, "guest1", "https://example.com", Instant.now(), null);
        when(repository.findByCode("guest1")).thenReturn(Optional.of(guestLink));
        assertThatThrownBy(() -> guard.requireOwnerOrAdmin("guest1", other))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(guard.requireOwnerOrAdmin("guest1", admin)).isSameAs(guestLink);
    }

    @Test
    void throwsUrlNotFoundWhenCodeMissing() {
        AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "u@example.com", UserRole.USER);
        when(repository.findByCode("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> guard.requireOwnerOrAdmin("missing", user))
                .isInstanceOf(UrlNotFoundException.class);
    }
}
