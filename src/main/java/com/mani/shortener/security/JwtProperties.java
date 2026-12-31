package com.mani.shortener.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Authentication and JWT configuration bound from {@code app.auth.*}.
 */
@ConfigurationProperties(prefix = "app.auth")
public record JwtProperties(
        String jwtSecret,
        long accessTokenTtlMinutes,
        long refreshTokenTtlDays,
        boolean cookieSecure
) {
    public JwtProperties {
        if (accessTokenTtlMinutes <= 0) {
            accessTokenTtlMinutes = 15;
        }
        if (refreshTokenTtlDays <= 0) {
            refreshTokenTtlDays = 7;
        }
    }
}
