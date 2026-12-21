package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.shortener.ai.AiClient;
import com.mani.shortener.dto.AliasSuggestionResponse;
import com.mani.shortener.service.AiAliasSuggestionService;
import com.mani.shortener.service.ReservedCodeValidator;
import com.mani.shortener.service.UrlValidationService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AiAliasSuggestionServiceTest {

    private AiClient aiClient;
    private AiAliasSuggestionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        aiClient = mock(AiClient.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        service = new AiAliasSuggestionService(
                aiClient,
                new UrlValidationService(),
                new ReservedCodeValidator(),
                redis,
                new ObjectMapper()
        );
    }

    @Test
    void shouldUseGeminiSuggestionsAndFilterReservedRoutes() {
        when(aiClient.generateJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"suggestions\":[\"api\",\"gh-rapidurl\",\"rapid-go\"],\"category\":\"Developer\"}"
        ));

        AliasSuggestionResponse res = service.suggest("https://github.com/manikanta2834/RapidURL");

        assertThat(res.aiGenerated()).isTrue();
        assertThat(res.category()).isEqualTo("Developer");
        assertThat(res.suggestions()).containsExactly("gh-rapidurl", "rapid-go");
    }

    @Test
    void shouldReturnDeterministicFallbackWhenGeminiUnconfigured() {
        when(aiClient.generateJson(anyString(), anyString())).thenReturn(Optional.empty());

        AliasSuggestionResponse res = service.suggest("https://github.com/manikanta2834/RapidURL");

        assertThat(res.aiGenerated()).isFalse();
        assertThat(res.category()).isEqualTo("Developer");
        assertThat(res.suggestions()).isNotEmpty();
    }
}
