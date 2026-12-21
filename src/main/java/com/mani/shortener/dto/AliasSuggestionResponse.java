package com.mani.shortener.dto;

import java.util.List;

public record AliasSuggestionResponse(
        List<String> suggestions,
        String category,
        boolean aiGenerated
) {}
