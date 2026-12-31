package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.JwtProperties;
import com.mani.shortener.security.JwtService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class JwtServiceTest {

    private static final String TEST_SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void generatesAndValidatesAccessToken() {
        Instant fixedNow = Instant.parse("2026-12-30T15:00:00Z");
        Clock clock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        JwtService jwtService = new JwtService(
                new JwtProperties(TEST_SECRET, 15, 7, false),
                new MockEnvironment(),
                clock
        );

        UUID userId = UUID.randomUUID();
        User user = new User(userId, "alice@example.com", "hash", "Alice", UserRole.ADMIN, fixedNow);
        String token = jwtService.generateAccessToken(user);

        Optional<AuthenticatedUser> parsed = jwtService.parseAndValidate(token);
        assertThat(parsed).isPresent();
        assertThat(parsed.get().id()).isEqualTo(userId);
        assertThat(parsed.get().email()).isEqualTo("alice@example.com");
        assertThat(parsed.get().role()).isEqualTo(UserRole.ADMIN);
        assertThat(parsed.get().isAdmin()).isTrue();
    }

    @Test
    void rejectsExpiredAndTamperedTokens() {
        Instant issuedAt = Instant.parse("2026-12-30T15:00:00Z");
        JwtProperties props = new JwtProperties(TEST_SECRET, 15, 7, false);
        JwtService issuer = new JwtService(props, new MockEnvironment(), Clock.fixed(issuedAt, ZoneOffset.UTC));

        User user = new User(UUID.randomUUID(), "bob@example.com", "hash", "Bob", UserRole.USER, issuedAt);
        String token = issuer.generateAccessToken(user);

        // 16 minutes later -> expired
        JwtService verifierAfterExpiry = new JwtService(
                props,
                new MockEnvironment(),
                Clock.fixed(issuedAt.plusSeconds(16 * 60), ZoneOffset.UTC)
        );
        assertThat(verifierAfterExpiry.parseAndValidate(token)).isEmpty();

        // Tampered token
        assertThat(issuer.parseAndValidate(token + "tamper")).isEmpty();

        // Signed with different secret
        JwtService otherKeyService = new JwtService(
                new JwtProperties("fedcba9876543210fedcba9876543210", 15, 7, false),
                new MockEnvironment(),
                Clock.fixed(issuedAt, ZoneOffset.UTC)
        );
        assertThat(otherKeyService.parseAndValidate(token)).isEmpty();

        // Missing subject claim must return empty instead of throwing NullPointerException
        String tokenWithoutSub = io.jsonwebtoken.Jwts.builder()
                .issuer("rapidurl")
                .claim("email", "bob@example.com")
                .claim("role", "USER")
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(TEST_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .compact();
        assertThat(issuer.parseAndValidate(tokenWithoutSub)).isEmpty();

        // Wrong issuer claim must be rejected
        String tokenWrongIssuer = io.jsonwebtoken.Jwts.builder()
                .issuer("other-service")
                .subject(UUID.randomUUID().toString())
                .claim("email", "bob@example.com")
                .claim("role", "USER")
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(TEST_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .compact();
        assertThat(issuer.parseAndValidate(tokenWrongIssuer)).isEmpty();
    }

    @Test
    void failsFastOnShortSecretOrMissingSecretInDockerProfile() {
        Clock clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);

        assertThatThrownBy(() -> new JwtService(
                new JwtProperties("too-short", 15, 7, false),
                new MockEnvironment(),
                clock
        )).isInstanceOf(IllegalStateException.class);

        MockEnvironment dockerEnv = new MockEnvironment().withProperty("spring.profiles.active", "docker");
        dockerEnv.setActiveProfiles("docker");
        assertThatThrownBy(() -> new JwtService(
                new JwtProperties("", 15, 7, false),
                dockerEnv,
                clock
        )).isInstanceOf(IllegalStateException.class);
    }
}
