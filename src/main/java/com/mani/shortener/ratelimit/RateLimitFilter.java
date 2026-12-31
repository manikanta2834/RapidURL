package com.mani.shortener.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.shortener.dto.ApiErrorResponse;
import com.mani.shortener.monitoring.MetricsService;
import com.mani.shortener.security.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces distributed per-IP rate limits on URL creation and redirect endpoints.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final ClientIpResolver ipResolver;
    private final ObjectMapper objectMapper;
    private final MetricsService metricsService;
    private final int createLimit;
    private final int createWindowSeconds;
    private final int redirectLimit;
    private final int redirectWindowSeconds;
    private final int authLimit;
    private final int authWindowSeconds;

    public RateLimitFilter(
            RateLimiter rateLimiter,
            ClientIpResolver ipResolver,
            ObjectMapper objectMapper,
            MetricsService metricsService,
            int createLimit,
            int createWindowSeconds,
            int redirectLimit,
            int redirectWindowSeconds) {
        this(
                rateLimiter,
                ipResolver,
                objectMapper,
                metricsService,
                createLimit,
                createWindowSeconds,
                redirectLimit,
                redirectWindowSeconds,
                10,
                60
        );
    }

    @Autowired
    public RateLimitFilter(
            RateLimiter rateLimiter,
            ClientIpResolver ipResolver,
            ObjectMapper objectMapper,
            MetricsService metricsService,
            @Value("${app.rate-limit.create-limit:30}") int createLimit,
            @Value("${app.rate-limit.create-window-seconds:60}") int createWindowSeconds,
            @Value("${app.rate-limit.redirect-limit:300}") int redirectLimit,
            @Value("${app.rate-limit.redirect-window-seconds:60}") int redirectWindowSeconds,
            @Value("${app.rate-limit.auth-limit:10}") int authLimit,
            @Value("${app.rate-limit.auth-window-seconds:60}") int authWindowSeconds) {
        this.rateLimiter = rateLimiter;
        this.ipResolver = ipResolver;
        this.objectMapper = objectMapper;
        this.metricsService = metricsService;
        this.createLimit = createLimit;
        this.createWindowSeconds = createWindowSeconds;
        this.redirectLimit = redirectLimit;
        this.redirectWindowSeconds = redirectWindowSeconds;
        this.authLimit = authLimit;
        this.authWindowSeconds = authWindowSeconds;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        String method = request.getMethod();

        boolean isAuth = "POST".equalsIgnoreCase(method)
                && ("/api/v1/auth/login".equals(path)
                || "/api/v1/auth/register".equals(path)
                || "/api/v1/auth/refresh".equals(path)
                || "/api/v1/auth/logout".equals(path));
        boolean isCreate = "POST".equalsIgnoreCase(method)
                && ("/api/v1/urls".equals(path) || path.startsWith("/api/v1/ai/"));
        boolean isRedirect = "GET".equalsIgnoreCase(method) && !path.startsWith("/api/");

        if (!isAuth && !isCreate && !isRedirect) {
            filterChain.doFilter(request, response);
            return;
        }

        String group = isAuth ? "auth" : (isCreate ? "create" : "redirect");
        int limit = isAuth ? authLimit : (isCreate ? createLimit : redirectLimit);
        int windowSeconds = isAuth ? authWindowSeconds : (isCreate ? createWindowSeconds : redirectWindowSeconds);
        String clientIp = ipResolver.resolve(request);
        String bucketKey = "rl:" + group + ":" + clientIp;

        RateLimitResult result = rateLimiter.tryAcquire(bucketKey, limit, windowSeconds);
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, result.remaining())));

        if (!result.allowed()) {
            metricsService.recordRateLimitRejected();
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(result.retryAfterSeconds()));
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            ApiErrorResponse body = new ApiErrorResponse(
                    Instant.now(),
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                    "Rate limit exceeded. Retry after " + result.retryAfterSeconds() + " seconds.",
                    path,
                    MDC.get("correlationId")
            );
            objectMapper.writeValue(response.getWriter(), body);
            return;
        }

        filterChain.doFilter(request, response);
    }
}
