package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mani.shortener.monitoring.MetricsService;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.ratelimit.RateLimitResult;
import com.mani.shortener.ratelimit.RateLimiter;
import com.mani.shortener.security.ClientIpResolver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    @Test
    void shouldReturn429AndRetryAfterWhenLimitExceeded() throws Exception {
        RateLimiter limiter = mock(RateLimiter.class);
        when(limiter.tryAcquire(anyString(), anyInt(), anyInt()))
                .thenReturn(new RateLimitResult(false, 0, 15));

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RateLimitFilter filter = new RateLimitFilter(
                limiter,
                new ClientIpResolver("127.0.0.1/32"),
                mapper,
                new MetricsService(new SimpleMeterRegistry()),
                30, 60, 300, 60
        );

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/urls");
        req.setRemoteAddr("198.51.100.10");
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("15");
        assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(res.getContentAsString()).contains("Rate limit exceeded");
    }

    @Test
    void shouldEnforceStricterAuthRateLimitOnLoginEndpoint() throws Exception {
        RateLimiter limiter = mock(RateLimiter.class);
        when(limiter.tryAcquire("rl:auth:203.0.113.5", 10, 60))
                .thenReturn(new RateLimitResult(false, 0, 42));

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RateLimitFilter filter = new RateLimitFilter(
                limiter,
                new ClientIpResolver("127.0.0.1/32"),
                mapper,
                new MetricsService(new SimpleMeterRegistry()),
                30, 60, 300, 60, 10, 60
        );

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req.setRemoteAddr("203.0.113.5");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("10");
        assertThat(res.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("42");

        MockHttpServletRequest logoutReq = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        logoutReq.setRemoteAddr("203.0.113.5");
        MockHttpServletResponse logoutRes = new MockHttpServletResponse();
        filter.doFilter(logoutReq, logoutRes, new MockFilterChain());
        assertThat(logoutRes.getStatus()).isEqualTo(429);
    }
}
