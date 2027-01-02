package com.mani.shortener.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for updating the destination URL and expiration of an owned short URL.
 */
public record UpdateUrlRequest(
        @NotBlank(message = "Destination URL is required")
        @Size(max = 2048, message = "URL must not exceed 2048 characters")
        String longUrl,

        @Min(value = 1, message = "TTL must be at least 1 day")
        @Max(value = 3650, message = "TTL must not exceed 3650 days")
        Long ttlDays
) {}
