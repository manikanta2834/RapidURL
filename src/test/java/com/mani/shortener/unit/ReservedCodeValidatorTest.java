package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.exception.InvalidUrlException;
import com.mani.shortener.service.ReservedCodeValidator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReservedCodeValidatorTest {

    private final ReservedCodeValidator validator = new ReservedCodeValidator();

    @ParameterizedTest
    @ValueSource(strings = {"api", "API", "dashboard", "actuator", "assets", "health", "swagger-ui"})
    void shouldRejectReservedSystemRoutes(String alias) {
        assertThatThrownBy(() -> validator.validateNotReserved(alias))
                .isInstanceOf(InvalidUrlException.class)
                .hasMessageContaining("reserved");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gh-rapidurl", "my_docs", "promo2026"})
    void shouldAllowValidCustomAliases(String alias) {
        assertThatCode(() -> validator.validateNotReserved(alias)).doesNotThrowAnyException();
    }
}
