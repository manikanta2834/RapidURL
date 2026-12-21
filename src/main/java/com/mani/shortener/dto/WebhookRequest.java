package com.mani.shortener.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record WebhookRequest(
        @NotBlank(message = "webhookUrl must not be blank")
        @Size(max = 2048)
        String webhookUrl,

        @Min(value = 1, message = "thresholdClicks must be at least 1")
        long thresholdClicks
) {}
