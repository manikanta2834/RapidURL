package com.mani.shortener.controller;

import com.mani.shortener.analytics.ClickEvent;
import com.mani.shortener.analytics.ClickEventPublisher;
import com.mani.shortener.analytics.IpHashService;
import com.mani.shortener.dto.PagedLinksResponse;
import com.mani.shortener.dto.ShortenRequest;
import com.mani.shortener.dto.ShortenResponse;
import com.mani.shortener.exception.InvalidCredentialsException;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.ClientIpResolver;
import com.mani.shortener.service.UrlShortenerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP endpoints for URL shortening, redirection, user link history, and deletion.
 */
@RestController
public class UrlController {

    private final UrlShortenerService service;
    private final ClickEventPublisher clickEventPublisher;
    private final ClientIpResolver ipResolver;
    private final IpHashService ipHashService;
    private final Clock clock;

    public UrlController(
            UrlShortenerService service,
            ClickEventPublisher clickEventPublisher,
            ClientIpResolver ipResolver,
            IpHashService ipHashService,
            Clock clock) {
        this.service = service;
        this.clickEventPublisher = clickEventPublisher;
        this.ipResolver = ipResolver;
        this.ipHashService = ipHashService;
        this.clock = clock;
    }

    @PostMapping("/api/v1/urls")
    public ResponseEntity<ShortenResponse> shorten(
            @Valid @RequestBody ShortenRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID userId = user != null ? user.id() : null;
        ShortenResponse response = service.shorten(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/api/v1/urls/me")
    public ResponseEntity<PagedLinksResponse> myLinks(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AuthenticatedUser user) {
        if (user == null) {
            throw new InvalidCredentialsException("Authentication required");
        }
        return ResponseEntity.ok(service.listByUser(user.id(), page, size));
    }

    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code, HttpServletRequest request) {
        String longUrl = service.resolve(code);

        ClickEvent event = new ClickEvent(
                UUID.randomUUID(),
                code,
                clock.instant(),
                ipHashService.hash(ipResolver.resolve(request)),
                request.getHeader(HttpHeaders.USER_AGENT),
                request.getHeader(HttpHeaders.REFERER)
        );
        clickEventPublisher.publish(event);

        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(longUrl).toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @DeleteMapping("/api/v1/urls/{code}")
    public ResponseEntity<Void> delete(
            @PathVariable String code,
            @AuthenticationPrincipal AuthenticatedUser user) {
        service.delete(code, user);
        return ResponseEntity.noContent().build();
    }
}
