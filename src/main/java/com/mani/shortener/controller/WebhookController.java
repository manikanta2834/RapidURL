package com.mani.shortener.controller;

import com.mani.shortener.dto.WebhookRequest;
import com.mani.shortener.dto.WebhookResponse;
import com.mani.shortener.security.AuthenticatedUser;
import com.mani.shortener.security.UrlOwnershipGuard;
import com.mani.shortener.service.WebhookService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/urls/{code}/webhook")
public class WebhookController {

    private final WebhookService webhookService;
    private final UrlOwnershipGuard ownershipGuard;

    public WebhookController(WebhookService webhookService, UrlOwnershipGuard ownershipGuard) {
        this.webhookService = webhookService;
        this.ownershipGuard = ownershipGuard;
    }

    @PostMapping
    public ResponseEntity<WebhookResponse> upsert(
            @PathVariable String code,
            @Valid @RequestBody WebhookRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ownershipGuard.requireOwnerOrAdmin(code, user);
        return ResponseEntity.ok(webhookService.upsert(code, request));
    }

    @GetMapping
    public ResponseEntity<WebhookResponse> get(
            @PathVariable String code,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ownershipGuard.requireOwnerOrAdmin(code, user);
        return ResponseEntity.ok(webhookService.get(code));
    }
}
