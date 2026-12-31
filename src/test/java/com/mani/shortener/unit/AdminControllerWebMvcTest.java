package com.mani.shortener.unit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.controller.AdminController;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.monitoring.MetricsService;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.JwtService;
import com.mani.shortener.security.SecurityConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AdminController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@Import({SecurityConfig.class, JwtService.class, GlobalExceptionHandler.class, AdminControllerWebMvcTest.TestBeans.class})
@TestPropertySource(properties = "app.auth.jwt-secret=0123456789abcdef0123456789abcdef")
class AdminControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private MetricsService metricsService;

    @MockitoBean
    private DataSource dataSource;

    @MockitoBean
    private RedisConnectionFactory redisConnectionFactory;

    @TestConfiguration
    static class TestBeans {
        @Bean
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        MetricsService metricsService() {
            return new MetricsService(new SimpleMeterRegistry());
        }
    }

    @Test
    void enforcesAdminRoleAndReturnsSystemMetrics() throws Exception {
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        String userJwt = jwtService.generateAccessToken(
                new User(UUID.randomUUID(), "user@example.com", "hash", "User", UserRole.USER, now));
        String adminJwt = jwtService.generateAccessToken(
                new User(UUID.randomUUID(), "admin@example.com", "hash", "Admin", UserRole.ADMIN, now));

        mockMvc.perform(get("/api/v1/admin/system-metrics")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/system-metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userJwt))
                .andExpect(status().isForbidden());

        Connection sqlConn = mock(Connection.class);
        Statement stmt = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(sqlConn);
        when(sqlConn.createStatement()).thenReturn(stmt);

        RedisConnection redisConn = mock(RedisConnection.class);
        when(redisConnectionFactory.getConnection()).thenReturn(redisConn);
        when(redisConn.ping()).thenReturn("PONG");

        metricsService.recordCacheHit();
        metricsService.recordCacheHit();
        metricsService.recordCacheHit();
        metricsService.recordCacheMiss();

        mockMvc.perform(get("/api/v1/admin/system-metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheHits").value(3))
                .andExpect(jsonPath("$.cacheMisses").value(1))
                .andExpect(jsonPath("$.cacheHitRatioPercent").value(75.0))
                .andExpect(jsonPath("$.postgresStatus").value("UP"))
                .andExpect(jsonPath("$.redisStatus").value("UP"));
    }
}
