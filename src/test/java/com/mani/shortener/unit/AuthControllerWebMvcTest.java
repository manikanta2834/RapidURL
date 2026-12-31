package com.mani.shortener.unit;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mani.shortener.controller.AuthController;
import com.mani.shortener.domain.User;
import com.mani.shortener.domain.UserRole;
import com.mani.shortener.dto.AuthResponse;
import com.mani.shortener.dto.UserProfileResponse;
import com.mani.shortener.exception.EmailAlreadyExistsException;
import com.mani.shortener.exception.GlobalExceptionHandler;
import com.mani.shortener.exception.InvalidCredentialsException;
import com.mani.shortener.ratelimit.RateLimitFilter;
import com.mani.shortener.security.JwtService;
import com.mani.shortener.security.SecurityConfig;
import com.mani.shortener.service.AuthService;
import com.mani.shortener.service.AuthService.AuthResult;
import jakarta.servlet.http.Cookie;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = RateLimitFilter.class)
)
@Import({SecurityConfig.class, JwtService.class, GlobalExceptionHandler.class, AuthControllerWebMvcTest.TestBeans.class})
@TestPropertySource(properties = "app.auth.jwt-secret=0123456789abcdef0123456789abcdef")
class AuthControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @TestConfiguration
    static class TestBeans {
        @Bean
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void registerSetsHttpOnlyRefreshCookieAndReturns201() throws Exception {
        UUID userId = UUID.randomUUID();
        AuthResponse response = new AuthResponse(
                "jwt-token",
                900,
                new UserProfileResponse(userId, "alice@example.com", "Alice", UserRole.USER)
        );
        when(authService.register(any())).thenReturn(new AuthResult(response, "raw-refresh-123"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice@example.com","password":"StrongPassword1!","displayName":"Alice"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("rapidurl_refresh=raw-refresh-123")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.user.email").value("alice@example.com"));
    }

    @Test
    void duplicateEmailReturns409AndBadLoginReturns401() throws Exception {
        when(authService.register(any())).thenThrow(new EmailAlreadyExistsException("Email is already registered"));
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice@example.com","password":"StrongPassword1!","displayName":"Alice"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        when(authService.login(any())).thenThrow(new InvalidCredentialsException("Invalid email or password"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice@example.com","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void refreshLogoutAndMeEndpointsEnforceAuthAndCookies() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileResponse profile = new UserProfileResponse(userId, "alice@example.com", "Alice", UserRole.USER);
        when(authService.refresh("old-cookie"))
                .thenReturn(new AuthResult(new AuthResponse("new-jwt", 900, profile), "new-cookie"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("rapidurl_refresh", "old-cookie")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("rapidurl_refresh=new-cookie")))
                .andExpect(jsonPath("$.accessToken").value("new-jwt"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("rapidurl_refresh", "new-cookie")))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
        verify(authService).logout("new-cookie");

        // /me requires JWT
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());

        User user = new User(userId, "alice@example.com", "hash", "Alice", UserRole.USER, Instant.now());
        String jwt = jwtService.generateAccessToken(user);
        when(authService.getProfile(userId)).thenReturn(profile);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"));
    }

    @Test
    void rejectsWeakPasswordAndCrossSiteRefreshRequests() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice@example.com","password":"alllowercase","displayName":"Alice"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("rapidurl_refresh", "old-cookie"))
                        .header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
    }
}
