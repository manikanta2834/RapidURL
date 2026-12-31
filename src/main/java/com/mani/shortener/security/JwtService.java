package com.mani.shortener.security;

import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

/**
 * Signs and validates stateless HS256 JWT access tokens.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String ISSUER = "rapidurl";
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLE = "role";
    private static final int MIN_SECRET_BYTES = 32;
    private static final long CLOCK_SKEW_SECONDS = 30L;

    private final SecretKey signingKey;
    private final Duration accessTokenTtl;
    private final Clock clock;

    public JwtService(JwtProperties properties, Environment environment, Clock clock) {
        this.signingKey = resolveSigningKey(properties.jwtSecret(), environment);
        this.accessTokenTtl = Duration.ofMinutes(properties.accessTokenTtlMinutes());
        this.clock = clock;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(accessTokenTtl);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_ROLE, user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    public Optional<AuthenticatedUser> parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(ISSUER)
                    .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                    .clock(() -> Date.from(Instant.now(clock)))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String subject = claims.getSubject();
            String email = claims.get(CLAIM_EMAIL, String.class);
            String roleName = claims.get(CLAIM_ROLE, String.class);
            if (subject == null || email == null || roleName == null) {
                return Optional.empty();
            }
            UUID userId = UUID.fromString(subject);
            UserRole role = UserRole.valueOf(roleName);
            return Optional.of(new AuthenticatedUser(userId, email, role));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static SecretKey resolveSigningKey(String rawSecret, Environment environment) {
        if (rawSecret != null && !rawSecret.isBlank()) {
            byte[] keyBytes = rawSecret.getBytes(StandardCharsets.UTF_8);
            if (keyBytes.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException(
                        "app.auth.jwt-secret must be at least 32 bytes for HS256 signing");
            }
            return Keys.hmacShaKeyFor(keyBytes);
        }

        boolean requiresExplicitSecret = environment != null && Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "docker".equalsIgnoreCase(p) || "prod".equalsIgnoreCase(p));
        if (requiresExplicitSecret) {
            throw new IllegalStateException(
                    "JWT_SECRET must be configured (>= 32 bytes) when docker or prod profile is active");
        }

        log.warn("app.auth.jwt-secret is not set; generating an ephemeral HS256 key for local/test use only");
        return Jwts.SIG.HS256.key().build();
    }
}
