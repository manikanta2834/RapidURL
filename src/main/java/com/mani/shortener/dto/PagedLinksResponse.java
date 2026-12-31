package com.mani.shortener.dto;

import java.util.List;

/**
 * Paginated list of shortened URLs owned by an authenticated user.
 */
public record PagedLinksResponse(
        List<ShortenResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}
