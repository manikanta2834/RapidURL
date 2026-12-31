package com.mani.shortener.service;

import com.mani.shortener.domain.RefreshToken;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.dto.AuthResponse;
import com.mani.shortener.dto.LoginRequest;
import com.mani.shortener.dto.RegisterRequest;
import com.mani.shortener.dto.UserProfileResponse;
import com.mani.shortener.exception.EmailAlreadyExistsException;
import com.mani.shortener.exception.InvalidCredentialsException;
import com.mani.shortener.exception.InvalidRefreshTokenException;
import com.mani.shortener.repository.RefreshTokenRepository;
import com.mani.shortener.repository.UserRepository;
import com.mani.shortener.security.JwtProperties;
import com.mani.shortener.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles user registration, password authentication, and rotating refresh tokens.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();
    private static final String CLEANUP_LOCK_KEY = "lock:auth:cleanup";
    private static final Duration CLEANUP_LOCK_TTL = Duration.ofMinutes(5);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final Clock clock;
    private final DistributedLockService lockService;
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            Clock clock) {
        this(userRepository, refreshTokenRepository, passwordEncoder, jwtService, jwtProperties, clock, DistributedLockService.noop());
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            Clock clock,
            DistributedLockService lockService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
        this.lockService = lockService != null ? lockService : DistributedLockService.noop();
        this.dummyPasswordHash = passwordEncoder.encode("timing-guard-placeholder");
    }

    public record AuthResult(AuthResponse response, String rawRefreshToken) {}

    @Transactional
    public AuthResult register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyExistsException("Email is already registered");
        }

        Instant now = clock.instant();
        User user = new User(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                UserRole.USER,
                now
        );

        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new EmailAlreadyExistsException("Email is already registered");
        }

        return issueTokens(user, UUID.randomUUID(), now);
    }

    @Transactional
    public AuthResult login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (user == null) {
            // Run dummy BCrypt verification so non-existent accounts do not leak via response timing
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw new InvalidCredentialsException("Invalid email or password");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        return issueTokens(user, UUID.randomUUID(), clock.instant());
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException("Refresh token is missing");
        }

        Instant now = clock.instant();
        String tokenHash = sha256Hex(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidRefreshTokenException("Invalid refresh token"));

        if (stored.isRevoked()) {
            log.warn("Refresh token reuse detected for userId={} family={}",
                    stored.getUserId(), stored.getTokenFamily());
            refreshTokenRepository.revokeFamily(stored.getTokenFamily(), now);
            throw new InvalidRefreshTokenException("Refresh token has been revoked");
        }

        if (stored.isExpired(now)) {
            throw new InvalidRefreshTokenException("Refresh token has expired");
        }

        stored.revoke(now);
        refreshTokenRepository.save(stored);

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new InvalidRefreshTokenException("Account no longer exists"));

        return issueTokens(user, stored.getTokenFamily(), now);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(stored ->
                refreshTokenRepository.revokeFamily(stored.getTokenFamily(), clock.instant())
        );
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new InvalidRefreshTokenException("Account not found"));
        return toProfile(user);
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        if (!lockService.tryAcquire(CLEANUP_LOCK_KEY, CLEANUP_LOCK_TTL)) {
            return;
        }
        Instant cutoff = clock.instant().minus(Duration.ofDays(1));
        int deleted = refreshTokenRepository.deleteExpiredOrRevokedBefore(cutoff);
        if (deleted > 0) {
            log.info("Cleaned up {} expired or revoked refresh tokens", deleted);
        }
    }

    private AuthResult issueTokens(User user, UUID tokenFamily, Instant now) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueToken();
        Instant refreshExpiry = now.plus(Duration.ofDays(jwtProperties.refreshTokenTtlDays()));

        RefreshToken refreshToken = new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                tokenFamily,
                sha256Hex(rawRefreshToken),
                refreshExpiry,
                null,
                now
        );
        refreshTokenRepository.save(refreshToken);

        AuthResponse response = new AuthResponse(
                accessToken,
                jwtProperties.accessTokenTtlMinutes() * 60L,
                toProfile(user)
        );
        return new AuthResult(response, rawRefreshToken);
    }

    private static UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole()
        );
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
