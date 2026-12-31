package com.mani.shortener.unit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.AuthenticatedUser;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = SecurityConfigWebMvcTest.StubController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@Import({
        SecurityConfig.class,
        JwtService.class,
        SecurityConfigWebMvcTest.TestBeans.class,
        SecurityConfigWebMvcTest.StubController.class
})
@TestPropertySource(properties = "app.auth.jwt-secret=0123456789abcdef0123456789abcdef")
class SecurityConfigWebMvcTest {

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
    static class StubController {
        @GetMapping("/{code}")
        String redirect(@PathVariable String code) {
            return "ok:" + code;
        }

        @PostMapping("/api/v1/urls")
        String create() {
            return "created";
        }

        @PostMapping("/api/v1/auth/login")
        String login() {
            return "logged-in";
        }

        @GetMapping("/api/v1/analytics/{code}")
        String analytics(@PathVariable String code, @AuthenticationPrincipal AuthenticatedUser user) {
            return user.email() + ":" + code;
        }

        @DeleteMapping("/api/v1/urls/{code}")
        String deleteUrl(@PathVariable String code) {
            return "deleted:" + code;
        }

        @GetMapping("/api/v1/admin/ping")
        String adminPing() {
            return "pong";
        }
    }

    @Test
    void permitsPublicRedirectCreateAndAuthEndpoints() throws Exception {
        mockMvc.perform(get("/6LAze")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/urls")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")).andExpect(status().isOk());
    }

    @Test
    void returnsJson401WhenProtectedEndpointHasNoToken() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/6LAze"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/v1/analytics/6LAze"));

        mockMvc.perform(delete("/api/v1/urls/6LAze"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsAuthenticatedUserAndEnforcesAdminRoleWith403() throws Exception {
        Instant now = Instant.parse("2026-12-30T15:00:00Z");
        User regular = new User(UUID.randomUUID(), "user@example.com", "hash", "User", UserRole.USER, now);
        User admin = new User(UUID.randomUUID(), "admin@example.com", "hash", "Admin", UserRole.ADMIN, now);

        String userToken = jwtService.generateAccessToken(regular);
        String adminToken = jwtService.generateAccessToken(admin);

        mockMvc.perform(get("/api/v1/analytics/6LAze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/ping")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Access denied"));

        mockMvc.perform(get("/api/v1/admin/ping")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
