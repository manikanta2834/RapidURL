package com.mani.shortener.service;

import com.mani.shortener.exception.InvalidUrlException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Validates incoming URLs to prevent malformed inputs, non-HTTP(S) schemes, and open-redirect abuse.
 */
@Service
public class UrlValidationService {

    private static final int MAX_URL_LENGTH = 2048;
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    public String validateAndNormalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("URL must not be blank");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("URL must not exceed " + MAX_URL_LENGTH + " characters");
        }
        if (containsControlChars(trimmed)) {
            throw new InvalidUrlException("URL contains invalid control characters");
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new InvalidUrlException("Malformed URL syntax");
        }

        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new InvalidUrlException("URL must use http or https scheme");
        }

        if (uri.getRawUserInfo() != null) {
            throw new InvalidUrlException("URL must not contain embedded user credentials");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new InvalidUrlException("URL must contain a valid host");
        }

        return uri.toString();
    }

    private boolean containsControlChars(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c <= 0x1F || c == 0x7F) {
                return true;
            }
        }
        return false;
    }
}
