package com.mani.shortener.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for creating a shortened URL.
 */
public record ShortenRequest(
        @NotBlank(message = "longUrl must not be blank")
        @Size(max = 2048, message = "longUrl must not exceed 2048 characters")
        String longUrl,

        @Min(value = 1, message = "ttlDays must be at least 1")
        @Max(value = 3650, message = "ttlDays must not exceed 3650")
        Long ttlDays,

        @Pattern(
                regexp = "^[0-9a-zA-Z_-]{3,16}$",
                message = "customAlias must be 3-16 alphanumeric, '-' or '_' characters"
        )
        String customAlias,

        @Size(max = 32, message = "category must not exceed 32 characters")
        String category
) {
    public ShortenRequest(String longUrl, Long ttlDays) {
        this(longUrl, ttlDays, null, null);
    }
}
