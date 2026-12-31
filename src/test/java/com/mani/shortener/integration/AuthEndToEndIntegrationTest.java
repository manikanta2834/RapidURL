package com.mani.shortener.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.mani.shortener.dto.AuthResponse;
import com.mani.shortener.dto.LoginRequest;
import com.mani.shortener.dto.PagedLinksResponse;
import com.mani.shortener.dto.RegisterRequest;
import com.mani.shortener.dto.ShortenRequest;
import com.mani.shortener.dto.ShortenResponse;
import com.redis.testcontainers.RedisContainer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full-stack integration test for registration, login, refresh-token rotation,
 * link ownership (403 IDOR protection), My Links pagination, and public redirects.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class AuthEndToEndIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("shortener")
            .withUsername("shortener")
            .withPassword("testpass");

    @Container
    static RedisContainer redis = new RedisContainer("redis:7-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("app.auth.jwt-secret", () -> "integration-test-jwt-secret-key-32bytes!");
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @Test
    void shouldRegisterShortenEnforceOwnershipAndRotateTokens() throws Exception {
        // 1. Register Owner A
        ResponseEntity<AuthResponse> regA = restTemplate.postForEntity(
                "/api/v1/auth/register",
                new RegisterRequest("owner@example.com", "StrongPass123!", "Owner A"),
                AuthResponse.class
        );
        assertThat(regA.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(regA.getBody()).isNotNull();
        String ownerToken = regA.getBody().accessToken();
        List<String> cookiesA = regA.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(cookiesA).isNotNull().isNotEmpty();
        String refreshCookie1 = extractCookiePair(cookiesA.get(0));

        // 2. Register User B
        ResponseEntity<AuthResponse> regB = restTemplate.postForEntity(
                "/api/v1/auth/register",
                new RegisterRequest("other@example.com", "StrongPass123!", "User B"),
                AuthResponse.class
        );
        assertThat(regB.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String otherToken = regB.getBody().accessToken();

        // 3. Owner A creates a shortened link
        HttpHeaders ownerHeaders = new HttpHeaders();
        ownerHeaders.setBearerAuth(ownerToken);
        ResponseEntity<ShortenResponse> created = restTemplate.postForEntity(
                "/api/v1/urls",
                new HttpEntity<>(new ShortenRequest("https://example.com/private-owner-link", 7L), ownerHeaders),
                ShortenResponse.class
        );
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String code = created.getBody().code();

        // 4. Public redirect works without auth (use Redirect.NEVER to inspect 302 directly)
        HttpClient noRedirectClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        java.net.http.HttpResponse<Void> redirect = noRedirectClient.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/" + code)).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.discarding()
        );
        assertThat(redirect.statusCode()).isEqualTo(HttpStatus.FOUND.value());
        assertThat(redirect.headers().firstValue(HttpHeaders.LOCATION))
                .contains("https://example.com/private-owner-link");

        // 5. My Links returns Owner A's link
        ResponseEntity<PagedLinksResponse> myLinks = restTemplate.exchange(
                "/api/v1/urls/me",
                HttpMethod.GET,
                new HttpEntity<>(ownerHeaders),
                PagedLinksResponse.class
        );
        assertThat(myLinks.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(myLinks.getBody().items()).extracting(ShortenResponse::code).contains(code);

        // 6. User B cannot delete Owner A's link (403 Forbidden)
        HttpHeaders otherHeaders = new HttpHeaders();
        otherHeaders.setBearerAuth(otherToken);
        ResponseEntity<String> forbiddenDelete = restTemplate.exchange(
                "/api/v1/urls/" + code,
                HttpMethod.DELETE,
                new HttpEntity<>(otherHeaders),
                String.class
        );
        assertThat(forbiddenDelete.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 7. Refresh token rotates and old cookie replay triggers 401
        HttpHeaders refreshHeaders = new HttpHeaders();
        refreshHeaders.add(HttpHeaders.COOKIE, refreshCookie1);
        ResponseEntity<AuthResponse> rotated = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new HttpEntity<>(refreshHeaders), AuthResponse.class);
        assertThat(rotated.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> replay = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new HttpEntity<>(refreshHeaders), String.class);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // 8. Owner A can login and delete their own link (204)
        ResponseEntity<AuthResponse> loginA = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest("owner@example.com", "StrongPass123!"),
                AuthResponse.class
        );
        assertThat(loginA.getStatusCode()).isEqualTo(HttpStatus.OK);

        HttpHeaders freshOwnerHeaders = new HttpHeaders();
        freshOwnerHeaders.setBearerAuth(loginA.getBody().accessToken());
        ResponseEntity<Void> ownerDelete = restTemplate.exchange(
                "/api/v1/urls/" + code,
                HttpMethod.DELETE,
                new HttpEntity<>(freshOwnerHeaders),
                Void.class
        );
        assertThat(ownerDelete.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private static String extractCookiePair(String setCookieHeader) {
        int semi = setCookieHeader.indexOf(';');
        return semi > 0 ? setCookieHeader.substring(0, semi) : setCookieHeader;
    }
}
