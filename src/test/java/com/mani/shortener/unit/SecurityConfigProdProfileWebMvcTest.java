package com.mani.shortener.unit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.JwtService;
import com.mani.shortener.security.SecurityConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = SecurityConfigProdProfileWebMvcTest.StubDocsController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@Import({
        SecurityConfig.class,
        JwtService.class,
        SecurityConfigProdProfileWebMvcTest.TestBeans.class,
        SecurityConfigProdProfileWebMvcTest.StubDocsController.class
})
@ActiveProfiles("prod")
@TestPropertySource(properties = {
        "app.auth.jwt-secret=0123456789abcdef0123456789abcdef",
        "app.auth.cookie-secure=true",
        "app.analytics.ip-hash-salt=prod-test-salt-0123456789",
        "spring.datasource.password=prod-test-db-password-123",
        "spring.data.redis.password=prod-test-redis-password-123"
})
class SecurityConfigProdProfileWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @TestConfiguration
    static class TestBeans {
        @Bean
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @RestController
    static class StubDocsController {
        @GetMapping("/v3/api-docs")
        String apiDocs() {
            return "{}";
        }

        @GetMapping("/swagger-ui/index.html")
        String swaggerUi() {
            return "swagger";
        }
    }

    @Test
    void restrictsSwaggerAndOpenApiInProdProfile() throws Exception {
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        User regular = new User(UUID.randomUUID(), "user@example.com", "hash", "User", UserRole.USER, now);
        User admin = new User(UUID.randomUUID(), "admin@example.com", "hash", "Admin", UserRole.ADMIN, now);

        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateAccessToken(regular)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/v3/api-docs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateAccessToken(admin)))
                .andExpect(status().isOk());
    }
}
