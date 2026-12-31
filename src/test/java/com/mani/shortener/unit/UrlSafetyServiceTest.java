package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.shortener.ai.AiClient;
import com.mani.shortener.exception.InvalidUrlException;
import com.mani.shortener.security.UrlSafetyService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlSafetyServiceTest {

    private AiClient aiClient;
    private UrlSafetyService safetyService;

    @BeforeEach
    void setUp() {
        aiClient = mock(AiClient.class);
        when(aiClient.generateJson(anyString(), anyString())).thenReturn(Optional.empty());
        safetyService = new UrlSafetyService(aiClient, new ObjectMapper());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1:8080/admin",
            "http://169.254.169.254/latest/meta-data",
            "http://192.168.1.1/router",
            "http://100.64.0.1/internal",
            "http://0.0.0.0:8080/",
            "http://[fc00::1]/",
            "http://[::ffff:127.0.0.1]/",
            "http://localhost:3000",
            "https://xn--pple-43d.com/login"
    })
    void shouldRejectPrivateIpsAndPunycodeHomographs(String unsafeUrl) {
        assertThatThrownBy(() -> safetyService.checkSafe(unsafeUrl))
                .isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void shouldAllowLegitimateUrlWhenAiUnconfigured() {
        assertThatCode(() -> safetyService.checkSafe("https://github.com/manikanta2834"))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectUrlWhenGeminiFlagsHighPhishingRisk() {
        when(aiClient.generateJson(anyString(), anyString()))
                .thenReturn(Optional.of("{\"riskScore\":95,\"reason\":\"Credential harvesting impersonation\"}"));

        assertThatThrownBy(() -> safetyService.checkSafe("https://paypa1-secure-login.com/verify"))
                .isInstanceOf(InvalidUrlException.class)
                .hasMessageContaining("AI safety guard");
    }

    @Test
    void shouldAllowUrlWhenGeminiFlagsLowRisk() {
        when(aiClient.generateJson(anyString(), anyString()))
                .thenReturn(Optional.of("{\"riskScore\":5,\"reason\":\"Official repository\"}"));

        assertThatCode(() -> safetyService.checkSafe("https://github.com/manikanta2834"))
                .doesNotThrowAnyException();
    }
}
