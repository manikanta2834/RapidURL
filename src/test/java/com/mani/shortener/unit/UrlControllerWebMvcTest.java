package com.mani.shortener.unit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.analytics.ClickEventPublisher;
import com.mani.shortener.analytics.IpHashService;
import com.mani.shortener.controller.UrlController;
import com.mani.shortener.dto.ShortenResponse;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.exception.UrlExpiredException;
import com.mani.shortener.exception.UrlNotFoundException;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.ClientIpResolver;
import com.mani.shortener.service.UrlShortenerService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = UrlController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class UrlControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UrlShortenerService service;

    @MockitoBean
    private ClickEventPublisher clickEventPublisher;

    @MockitoBean
    private ClientIpResolver ipResolver;

    @MockitoBean
    private IpHashService ipHashService;

    @MockitoBean
    private Clock clock;

    @org.junit.jupiter.api.BeforeEach
    void setUpMocks() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-18T00:00:00Z"));
        when(ipResolver.resolve(any())).thenReturn("127.0.0.1");
        when(ipHashService.hash(any())).thenReturn("hashed-ip");
    }

    @Test
    void postShortenShouldReturn201() throws Exception {
        when(service.shorten(any(), any())).thenReturn(new ShortenResponse(
                "6LAze",
                "http://localhost:8080/6LAze",
                "https://example.com/long",
                Instant.parse("2026-12-18T00:00:00Z"),
                null
        ));

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longUrl\":\"https://example.com/long\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("6LAze"))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost:8080/6LAze"));
    }

    @Test
    void postShortenWithBlankUrlShouldReturn400() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longUrl\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void postShortenWithInvalidCustomAliasShouldReturn400() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longUrl\":\"https://example.com\",\"customAlias\":\"a!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getRedirectShouldReturn302WithLocation() throws Exception {
        when(service.resolve("6LAze")).thenReturn("https://example.com/long");

        mockMvc.perform(get("/6LAze"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "https://example.com/long"));
    }

    @Test
    void getMissingCodeShouldReturn404() throws Exception {
        when(service.resolve("unknown")).thenThrow(new UrlNotFoundException("unknown"));

        mockMvc.perform(get("/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getExpiredCodeShouldReturn410() throws Exception {
        when(service.resolve("old")).thenThrow(new UrlExpiredException("old"));

        mockMvc.perform(get("/old"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }
}
