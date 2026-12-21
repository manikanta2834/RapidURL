package com.mani.shortener.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AliasSuggestionRequest(
        @NotBlank(message = "longUrl must not be blank")
        @Size(max = 2048, message = "longUrl must not exceed 2048 characters")
        String longUrl
) {}
