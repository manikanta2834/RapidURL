package com.mani.shortener.dto;

import java.time.Instant;

/**
 * Standardized JSON error response returned by GlobalExceptionHandler.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        String correlationId
) {}
