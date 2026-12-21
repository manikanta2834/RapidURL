package com.mani.shortener.ai;

import java.util.Optional;

/**
 * Abstraction for LLM-backed JSON generation with graceful fallback when unconfigured or unavailable.
 */
public interface AiClient {

    Optional<String> generateJson(String systemPrompt, String userPrompt);
}
