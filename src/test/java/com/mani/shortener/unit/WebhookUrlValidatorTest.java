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
            "https://user:pass@example.com/hook",
            "https://127.0.0.1/hook",
            "https://localhost/hook",
            "https://192.168.1.10/hook",
            "https://100.64.0.1/hook",
            "https://0.0.0.0/hook",
            "https://[fc00::1]/hook",
            "https://[::ffff:127.0.0.1]/hook"
    })
    void shouldRejectNonHttpsAndPrivateTargets(String url) {
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(InvalidUrlException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://93.184.216.34/webhooks/rapidurl"
    })
    void shouldAllowPublicHttpsWebhook(String url) {
        assertThatCode(() -> validator.validate(url)).doesNotThrowAnyException();
    }
}
