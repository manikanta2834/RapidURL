package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.exception.InvalidUrlException;
import com.mani.shortener.service.UrlValidationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlValidationServiceTest {

    private final UrlValidationService validator = new UrlValidationService();

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com",
            "http://example.com/path?a=1&b=2#frag",
            "  https://github.com/manikanta2834  "
    })
    void shouldAcceptValidHttpAndHttpsUrls(String url) {
        String normalized = validator.validateAndNormalize(url);
        assertThat(normalized).startsWith("http");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "ftp://example.com/file",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "https://user:pass@example.com",
            "not a url",
            "https://"
    })
    void shouldRejectInvalidOrUnsafeUrls(String url) {
        assertThatThrownBy(() -> validator.validateAndNormalize(url))
                .isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void shouldRejectUrlExceedingMaxLength() {
        String oversized = "https://example.com/" + "a".repeat(2040);
        assertThatThrownBy(() -> validator.validateAndNormalize(oversized))
                .isInstanceOf(InvalidUrlException.class)
                .hasMessageContaining("2048");
    }
}
