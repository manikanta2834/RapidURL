package com.mani.shortener.dto;

import com.mani.shortener.domain.UserRole;
import java.util.UUID;

/**
 * Public user profile returned by auth endpoints.
 */
public record UserProfileResponse(
        UUID id,
        String email,
        String displayName,
        UserRole role
) {}
