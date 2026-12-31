package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mani.shortener.domain.RefreshToken;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.dto.LoginRequest;
import com.mani.shortener.dto.RegisterRequest;
import com.mani.shortener.exception.EmailAlreadyExistsException;
import com.mani.shortener.exception.InvalidCredentialsException;
import com.mani.shortener.exception.InvalidRefreshTokenException;
import com.mani.shortener.repository.RefreshTokenRepository;
import com.mani.shortener.repository.UserRepository;
import com.mani.shortener.security.JwtProperties;
import com.mani.shortener.security.JwtService;
import com.mani.shortener.service.AuthService;
import com.mani.shortener.service.AuthService.AuthResult;
import com.mani.shortener.service.DistributedLockService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T15:00:00Z");

    private UserRepository userRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4); // fast cost in unit tests
        JwtProperties props = new JwtProperties("0123456789abcdef0123456789abcdef", 15, 7, false);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        jwtService = new JwtService(props, new MockEnvironment(), clock);
        authService = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtService, props, clock);
    }

    @Test
    void registersUserWithNormalizedEmailAndIssuesTokens() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResult result = authService.register(new RegisterRequest("  Alice@Example.com ", "StrongPass123!", " Alice "));

        assertThat(result.response().user().email()).isEqualTo("alice@example.com");
        assertThat(result.response().user().displayName()).isEqualTo("Alice");
        assertThat(result.rawRefreshToken()).isNotBlank();
        assertThat(jwtService.parseAndValidate(result.response().accessToken())).isPresent();
    }

    @Test
    void rejectsDuplicateRegistrationAndBadCredentials() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice@example.com", "StrongPass123!", "Alice")
        )).isInstanceOf(EmailAlreadyExistsException.class);

        User user = new User(UUID.randomUUID(), "bob@example.com", passwordEncoder.encode("Correct123!"), "Bob", UserRole.USER, NOW);
        when(userRepository.findByEmailIgnoreCase("bob@example.com")).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> authService.login(new LoginRequest("bob@example.com", "WrongPass")))
                .isInstanceOf(InvalidCredentialsException.class);

        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@example.com", "AnyPass123!")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void rotatesRefreshTokenAndRevokesFamilyOnReuse() {
        UUID userId = UUID.randomUUID();
        UUID family = UUID.randomUUID();
        User user = new User(userId, "carol@example.com", "hash", "Carol", UserRole.USER, NOW);
        RefreshToken active = new RefreshToken(
                UUID.randomUUID(), userId, family, "active-hash", NOW.plus(7, ChronoUnit.DAYS), null, NOW
        );

        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(active));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        AuthResult rotated = authService.refresh("raw-token-value");
        assertThat(active.isRevoked()).isTrue();
        assertThat(rotated.response().user().email()).isEqualTo("carol@example.com");

        // Replaying an already-revoked token must revoke the whole family
        RefreshToken revoked = new RefreshToken(
                UUID.randomUUID(), userId, family, "revoked-hash", NOW.plus(7, ChronoUnit.DAYS), NOW.minusSeconds(5), NOW
        );
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> authService.refresh("replayed-token"))
                .isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository).revokeFamily(eq(family), eq(NOW));
    }

    @Test
    void skipsTokenCleanupWhenDistributedLockIsHeld() {
        DistributedLockService lockService = mock(DistributedLockService.class);
        when(lockService.tryAcquire(eq("lock:auth:cleanup"), any(Duration.class))).thenReturn(false);

        JwtProperties props = new JwtProperties("0123456789abcdef0123456789abcdef", 15, 7, false);
        AuthService lockedService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtService,
                props,
                Clock.fixed(NOW, ZoneOffset.UTC),
                lockService
        );

        lockedService.cleanupExpiredTokens();
        verify(refreshTokenRepository, never()).deleteExpiredOrRevokedBefore(any());
    }
}
