package com.mani.shortener.dto;

/**
 * Authentication response containing short-lived JWT access token and user profile.
 */
public record AuthResponse(
        String accessToken,
        long expiresInSeconds,
        UserProfileResponse user
) {}
