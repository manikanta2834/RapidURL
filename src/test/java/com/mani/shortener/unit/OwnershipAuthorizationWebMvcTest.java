package com.mani.shortener.unit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.analytics.ClickEventPublisher;
import com.mani.shortener.analytics.IpHashService;
import com.mani.shortener.controller.AnalyticsController;
import com.mani.shortener.controller.UrlController;
import com.mani.shortener.controller.WebhookController;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.dto.AnalyticsResponse;
import com.mani.shortener.dto.PagedLinksResponse;
import com.mani.shortener.dto.ShortenResponse;
import com.mani.shortener.dto.WebhookResponse;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.ClientIpResolver;
import com.mani.shortener.security.JwtService;
import com.mani.shortener.security.SecurityConfig;
import com.mani.shortener.security.UrlOwnershipGuard;
import com.mani.shortener.service.AiAnalyticsInsightService;
import com.mani.shortener.service.AnalyticsQueryService;
import com.mani.shortener.service.UrlShortenerService;
import com.mani.shortener.service.WebhookService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = {UrlController.class, AnalyticsController.class, WebhookController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@Import({SecurityConfig.class, JwtService.class, GlobalExceptionHandler.class, OwnershipAuthorizationWebMvcTest.TestBeans.class})
@TestPropertySource(properties = "app.auth.jwt-secret=0123456789abcdef0123456789abcdef")
class OwnershipAuthorizationWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UrlShortenerService urlShortenerService;

    @MockitoBean
    private ClickEventPublisher clickEventPublisher;

    @MockitoBean
    private ClientIpResolver ipResolver;

    @MockitoBean
    private IpHashService ipHashService;

    @MockitoBean
    private AnalyticsQueryService analyticsQueryService;

    @MockitoBean
    private AiAnalyticsInsightService insightService;

    @MockitoBean
    private WebhookService webhookService;

    @MockitoBean
    private UrlOwnershipGuard ownershipGuard;

    @TestConfiguration
    static class TestBeans {
        @Bean
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void enforcesOwnershipAcrossDeleteAnalyticsWebhookAndReturnsMyLinks() throws Exception {
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        UUID ownerId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();

        String ownerJwt = jwtService.generateAccessToken(
                new User(ownerId, "owner@example.com", "hash", "Owner", UserRole.USER, now));
        String otherJwt = jwtService.generateAccessToken(
                new User(otherId, "other@example.com", "hash", "Other", UserRole.USER, now));

        // My Links returns owner's paginated URLs
        when(urlShortenerService.listByUser(ownerId, 0, 20)).thenReturn(new PagedLinksResponse(
                List.of(new ShortenResponse("own1", "http://localhost:8080/own1", "https://example.com", now, null)),
                0, 20, 1, 1
        ));
        mockMvc.perform(get("/api/v1/urls/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value("own1"))
                .andExpect(jsonPath("$.totalElements").value(1));

        // Cross-user delete -> 403
        doThrow(new AccessDeniedException("You do not have permission to delete this link"))
                .when(urlShortenerService).delete(any(), any());
        mockMvc.perform(delete("/api/v1/urls/own1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Owner delete -> 204
        doNothing().when(urlShortenerService).delete(any(), any());
        mockMvc.perform(delete("/api/v1/urls/own1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                .andExpect(status().isNoContent());

        // Cross-user analytics -> 403
        when(ownershipGuard.requireOwnerOrAdmin(any(), any()))
                .thenThrow(new AccessDeniedException("You do not have permission to access this link"));
        mockMvc.perform(get("/api/v1/analytics/own1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherJwt))
                .andExpect(status().isForbidden());

        // Owner analytics & webhook -> 200
        doReturn(null).when(ownershipGuard).requireOwnerOrAdmin(any(), any());
        when(analyticsQueryService.getAnalytics("own1"))
                .thenReturn(new AnalyticsResponse("own1", 5L, List.of(), List.of()));
        mockMvc.perform(get("/api/v1/analytics/own1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalClicks").value(5));

        when(webhookService.upsert(any(), any()))
                .thenReturn(new WebhookResponse("own1", "https://hooks.example.com/hook", 100L, null));
        mockMvc.perform(post("/api/v1/urls/own1/webhook")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"webhookUrl\":\"https://hooks.example.com/hook\",\"thresholdClicks\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("own1"));
    }
}
