package com.mani.shortener.unit;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.controller.AnalyticsController;
import com.mani.shortener.dto.AnalyticsInsightResponse;
import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.dto.AnalyticsResponse.DailyClickStat;
import com.mani.shortener.dto.AnalyticsResponse.RecentClick;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.UrlOwnershipGuard;
import com.mani.shortener.service.AiAnalyticsInsightService;
import com.mani.shortener.service.AnalyticsQueryService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AnalyticsController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AnalyticsControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalyticsQueryService analyticsQueryService;

    @MockitoBean
    private AiAnalyticsInsightService insightService;

    @MockitoBean
    private UrlOwnershipGuard ownershipGuard;

    @Test
    void shouldReturnAnalyticsForExistingShortCode() throws Exception {
        UUID eventId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        when(analyticsQueryService.getAnalytics("6LAze")).thenReturn(new AnalyticsResponse(
                "6LAze",
                12L,
                List.of(new DailyClickStat(LocalDate.of(2026, 12, 18), 12L)),
                List.of(new RecentClick(eventId, Instant.parse("2026-12-18T00:00:00Z"), "https://github.com", "curl"))
        ));

        mockMvc.perform(get("/api/v1/analytics/6LAze"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("6LAze"))
                .andExpect(jsonPath("$.totalClicks").value(12))
                .andExpect(jsonPath("$.dailyClicks[0].clicks").value(12))
                .andExpect(jsonPath("$.recentActivity[0].eventId").value(eventId.toString()));
    }

    @Test
    void shouldReturn404WhenShortCodeUnknown() throws Exception {
        when(analyticsQueryService.getAnalytics("unknown")).thenThrow(new UrlNotFoundException("unknown"));

        mockMvc.perform(get("/api/v1/analytics/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturnAiInsightSummary() throws Exception {
        when(insightService.getInsight("6LAze"))
                .thenReturn(new AnalyticsInsightResponse("6LAze", "Traffic spiked 2x today.", true));

        mockMvc.perform(get("/api/v1/analytics/6LAze/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Traffic spiked 2x today."))
                .andExpect(jsonPath("$.aiGenerated").value(true));
    }
}
