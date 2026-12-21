package com.mani.shortener.unit;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.controller.AiController;
import com.mani.shortener.dto.AliasSuggestionResponse;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.service.AiAliasSuggestionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AiController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AiControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiAliasSuggestionService aliasSuggestionService;

    @Test
    void shouldReturnAliasSuggestions() throws Exception {
        when(aliasSuggestionService.suggest("https://github.com/manikanta2834/RapidURL"))
                .thenReturn(new AliasSuggestionResponse(List.of("gh-rapidurl", "rapid-go"), "Developer", true));

        mockMvc.perform(post("/api/v1/ai/suggest-alias")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longUrl\":\"https://github.com/manikanta2834/RapidURL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("Developer"))
                .andExpect(jsonPath("$.suggestions[0]").value("gh-rapidurl"));
    }
}
