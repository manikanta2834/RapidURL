package com.mani.shortener.service;

import com.mani.shortener.exception.InvalidUrlException;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Prevents custom aliases from shadowing application, edge, or observability routes.
 */
@Service
public class ReservedCodeValidator {

    private static final Set<String> RESERVED_CODES = Set.of(
            "api",
            "dashboard",
            "actuator",
            "assets",
            "nginx-health",
            "favicon",
            "swagger-ui",
            "v3",
            "health",
            "metrics",
            "admin",
            "login",
            "register"
    );

    public void validateNotReserved(String code) {
        if (code == null) {
            return;
        }
        String normalized = code.trim().toLowerCase(Locale.ROOT);
        if (RESERVED_CODES.contains(normalized)) {
            throw new InvalidUrlException("Custom alias '" + code + "' is a reserved system route");
        }
    }
}
