package com.straja.incident.alert;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("straja.alerts")
public record AlertProperties(
        @Valid @DefaultValue Telegram telegram,
        @Valid @DefaultValue Retry retry,
        @Valid @DefaultValue CircuitBreaker circuitBreaker) {

    /**
     * @param baseUrl  Telegram Bot API root (overridden in tests)
     * @param botToken secret; when blank, Telegram alerts are stored as SKIPPED
     * @param chatId   the chat or channel that receives alerts
     */
    public record Telegram(
            @DefaultValue("https://api.telegram.org") @NotBlank String baseUrl,
            @DefaultValue("") String botToken,
            @DefaultValue("") String chatId,
            @DefaultValue("3s") @NotNull Duration connectTimeout,
            @DefaultValue("5s") @NotNull Duration readTimeout) {

        public boolean isConfigured() {
            return botToken != null && !botToken.isBlank() && chatId != null && !chatId.isBlank();
        }

        /** Never print the token. */
        @Override
        public String toString() {
            return "Telegram[baseUrl=" + baseUrl + ", configured=" + isConfigured() + "]";
        }
    }

    public record Retry(
            @DefaultValue("3") @Min(1) @Max(10) int maxAttempts,
            @DefaultValue("500ms") @NotNull Duration backoff) {
    }

    public record CircuitBreaker(
            @DefaultValue("50") @Min(1) @Max(100) int failureRatePercent,
            @DefaultValue("5") @Min(1) @Max(100) int minimumCalls,
            @DefaultValue("10") @Min(1) @Max(1000) int windowSize,
            @DefaultValue("30s") @NotNull Duration openDuration) {
    }
}
