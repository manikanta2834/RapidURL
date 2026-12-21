package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.exception.InvalidUrlException;
import com.mani.shortener.security.WebhookUrlValidator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookUrlValidatorTest {

    private final WebhookUrlValidator validator = new WebhookUrlValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com/hook",
            "https://127.0.0.1/hook",
            "https://localhost/hook",
            "https://192.168.1.10/hook"
    })
    void shouldRejectNonHttpsAndPrivateTargets(String url) {
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(InvalidUrlException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com/webhooks/rapidurl"
    })
    void shouldAllowPublicHttpsWebhook(String url) {
        assertThatCode(() -> validator.validate(url)).doesNotThrowAnyException();
    }
}
