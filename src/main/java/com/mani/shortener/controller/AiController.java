package com.mani.shortener.controller;

import com.mani.shortener.dto.AliasSuggestionRequest;
import com.mani.shortener.dto.AliasSuggestionResponse;
import com.mani.shortener.service.AiAliasSuggestionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI-powered endpoints for smart alias suggestions and link categorization.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiAliasSuggestionService aliasSuggestionService;

    public AiController(AiAliasSuggestionService aliasSuggestionService) {
        this.aliasSuggestionService = aliasSuggestionService;
    }

    @PostMapping("/suggest-alias")
    public ResponseEntity<AliasSuggestionResponse> suggestAlias(
            @Valid @RequestBody AliasSuggestionRequest request) {
        return ResponseEntity.ok(aliasSuggestionService.suggest(request.longUrl()));
    }
}
