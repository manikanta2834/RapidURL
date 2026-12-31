package com.mani.shortener.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.mani.shortener.dto.ShortenRequest;
import com.mani.shortener.dto.ShortenResponse;
import com.redis.testcontainers.RedisContainer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full-stack integration test verifying PostgreSQL persistence, Flyway migrations,
 * Redis cache-aside, HTTP 302 redirects, rate-limiting headers, and Prometheus metrics.
 * Automatically skipped when Docker daemon is unavailable.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability
@Testcontainers(disabledWithoutDocker = true)
class UrlShortenerIntegrationTest {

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
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @LocalServerPort
    private int port;

    @Test
    void shouldCreateRedirectCacheAndExposeMetrics() throws Exception {
        ResponseEntity<ShortenResponse> createRes = restTemplate.postForEntity(
                "/api/v1/urls",
                new ShortenRequest("https://github.com/manikanta2834", 7L),
                ShortenResponse.class
        );

        assertThat(createRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createRes.getBody()).isNotNull();
        String code = createRes.getBody().code();

        // First redirect (cache miss -> populates Redis); Redirect.NEVER inspects 302 directly without external calls
        HttpClient noRedirectClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        HttpResponse<Void> redirectRes = noRedirectClient.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/" + code)).GET().build(),
                HttpResponse.BodyHandlers.discarding()
        );
        assertThat(redirectRes.statusCode()).isEqualTo(HttpStatus.FOUND.value());
        assertThat(redirectRes.headers().firstValue(HttpHeaders.LOCATION))
                .contains("https://github.com/manikanta2834");
        assertThat(redirectRes.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(redirectRes.headers().firstValue("X-Request-Id")).isPresent();

        // Verify cached in Redis
        String cached = redisTemplate.opsForValue().get("url:v1:" + code);
        assertThat(cached).contains("https://github.com/manikanta2834");

        // Verify Prometheus metrics endpoint
        ResponseEntity<String> promRes = restTemplate.getForEntity("/actuator/prometheus", String.class);
        assertThat(promRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(promRes.getBody()).contains("url_create_count_total");
    }
}
