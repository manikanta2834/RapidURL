package com.mani.shortener.security;

import com.mani.shortener.domain.UrlMapping;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.repository.UrlMappingRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Enforces owner-or-admin authorization on link management, analytics, and webhook endpoints.
 */
@Component
public class UrlOwnershipGuard {

    private final UrlMappingRepository repository;

    public UrlOwnershipGuard(UrlMappingRepository repository) {
        this.repository = repository;
    }

    public UrlMapping requireOwnerOrAdmin(String code, AuthenticatedUser user) {
        if (user == null) {
            throw new AccessDeniedException("Authentication required");
        }
        UrlMapping mapping = repository.findByCode(code)
                .orElseThrow(() -> new UrlNotFoundException(code));
        assertOwnerOrAdmin(mapping, user);
        return mapping;
    }

    public static void assertOwnerOrAdmin(UrlMapping mapping, AuthenticatedUser user) {
        if (user == null) {
            throw new AccessDeniedException("Authentication required");
        }
        if (user.isAdmin()) {
            return;
        }
        if (mapping.getUserId() != null && mapping.getUserId().equals(user.id())) {
            return;
        }
        throw new AccessDeniedException("You do not have permission to access this link");
    }
}
