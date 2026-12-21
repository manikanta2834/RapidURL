package com.mani.shortener.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.shortener.ai.AiClient;
import com.mani.shortener.dto.AliasSuggestionResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Generates memorable custom alias suggestions and link categories using Gemini AI,
 * backed by Redis caching and a deterministic URL-slug fallback.
 */
@Service
public class AiAliasSuggestionService {

    private static final Logger log = LoggerFactory.getLogger(AiAliasSuggestionService.class);
    private static final String CACHE_PREFIX = "ai:alias:v1:";
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[0-9a-zA-Z_-]{3,16}$");

    private static final String SYSTEM_PROMPT = """
            You suggest short URL aliases and categories.
            Respond strictly as JSON: {"suggestions":["alias1","alias2","alias3"],"category":"<Developer|Docs|Social|Media|Commerce|General>"}.
            Each alias MUST be 3-16 characters matching ^[0-9a-zA-Z_-]{3,16}$ and concise.
            """;

    private final AiClient aiClient;
    private final UrlValidationService validationService;
    private final ReservedCodeValidator reservedCodeValidator;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public AiAliasSuggestionService(
            AiClient aiClient,
            UrlValidationService validationService,
            ReservedCodeValidator reservedCodeValidator,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper) {
        this.aiClient = aiClient;
        this.validationService = validationService;
        this.reservedCodeValidator = reservedCodeValidator;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public AliasSuggestionResponse suggest(String rawUrl) {
        String normalized = validationService.validateAndNormalize(rawUrl);
        String cacheKey = CACHE_PREFIX + sha256(normalized);

        Optional<AliasSuggestionResponse> cached = readCache(cacheKey);
        if (cached.isPresent()) {
            return cached.get();
        }

        Optional<String> aiRaw = aiClient.generateJson(SYSTEM_PROMPT, "URL: " + normalized);
        AliasSuggestionResponse result = aiRaw
                .flatMap(this::parseAiResponse)
                .filter(res -> !res.suggestions().isEmpty())
                .orElseGet(() -> fallbackSuggestions(normalized));

        writeCache(cacheKey, result);
        return result;
    }

    private Optional<AliasSuggestionResponse> parseAiResponse(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            List<String> valid = new ArrayList<>();
            for (JsonNode item : root.path("suggestions")) {
                String candidate = item.asText("").trim();
                if (isValidAndUnreserved(candidate)) {
                    valid.add(candidate);
                }
                if (valid.size() >= 3) {
                    break;
                }
            }
            String category = root.path("category").asText("General").trim();
            if (category.isEmpty() || category.length() > 32) {
                category = "General";
            }
            return Optional.of(new AliasSuggestionResponse(valid, category, true));
        } catch (Exception ex) {
            log.warn("Failed to parse Gemini alias response: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    AliasSuggestionResponse fallbackSuggestions(String normalizedUrl) {
        URI uri = URI.create(normalizedUrl);
        String host = uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        String domainLabel = host.contains(".") ? host.substring(0, host.indexOf('.')) : host;
        String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("^/+|/+$", "");

        String category = inferCategory(host);
        List<String> candidates = new ArrayList<>();

        if (!path.isEmpty()) {
            String[] segments = path.split("/");
            String last = segments[segments.length - 1].replaceAll("[^0-9a-zA-Z_-]", "");
            if (last.length() >= 3) {
                String combined = (domainLabel.substring(0, Math.min(4, domainLabel.length())) + "-" + last);
                addIfValid(candidates, combined.substring(0, Math.min(16, combined.length())));
            }
        }
        addIfValid(candidates, (domainLabel + "-link").substring(0, Math.min(16, domainLabel.length() + 5)));
        addIfValid(candidates, (domainLabel + "-go").substring(0, Math.min(16, domainLabel.length() + 3)));

        return new AliasSuggestionResponse(candidates, category, false);
    }

    private void addIfValid(List<String> list, String candidate) {
        if (isValidAndUnreserved(candidate) && !list.contains(candidate)) {
            list.add(candidate);
        }
    }

    private boolean isValidAndUnreserved(String candidate) {
        if (!ALIAS_PATTERN.matcher(candidate).matches()) {
            return false;
        }
        try {
            reservedCodeValidator.validateNotReserved(candidate);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private String inferCategory(String host) {
        if (host.contains("github") || host.contains("gitlab") || host.contains("stackoverflow")) {
            return "Developer";
        }
        if (host.contains("docs.") || host.contains("readthedocs") || host.contains("wikipedia")) {
            return "Docs";
        }
        if (host.contains("youtube") || host.contains("youtu.be") || host.contains("vimeo")) {
            return "Media";
        }
        return "General";
    }

    private Optional<AliasSuggestionResponse> readCache(String key) {
        try {
            String raw = redisTemplate.opsForValue().get(key);
            if (raw != null) {
                return Optional.of(objectMapper.readValue(raw, AliasSuggestionResponse.class));
            }
        } catch (DataAccessException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.debug("AI alias cache read skipped: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    private void writeCache(String key, AliasSuggestionResponse response) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(response), CACHE_TTL);
        } catch (DataAccessException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.debug("AI alias cache write skipped: {}", ex.getMessage());
        }
    }

    private String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            return String.valueOf(input.hashCode());
        }
    }
}
