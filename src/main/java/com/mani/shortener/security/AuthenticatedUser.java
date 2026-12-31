package com.mani.shortener.security;

import com.mani.shortener.domain.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Immutable authenticated principal extracted from a validated JWT access token.
 */
public record AuthenticatedUser(
        UUID id,
        String email,
        UserRole role
) {
    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public Collection<? extends GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
