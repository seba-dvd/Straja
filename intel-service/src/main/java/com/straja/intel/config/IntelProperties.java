package com.straja.intel.config;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Provider weights are relative: the score is the weighted average of the providers that answered.
 * Records that hold a secret override {@code toString} so it can never be printed.
 */
@Validated
@ConfigurationProperties("straja.intel")
public record IntelProperties(
        @Valid @DefaultValue AbuseIpDb abuseIpdb,
        @Valid @DefaultValue VirusTotal virusTotal,
        @Valid @DefaultValue GeoLite geoLite,
        @Valid @DefaultValue Cache cache,
        @Valid @DefaultValue Http http,
        @Valid @DefaultValue Retry retry,
        @Valid @DefaultValue CircuitBreaker circuitBreaker) {

    /** Free plan: 1,000 checks a day. */
    public record AbuseIpDb(
            @DefaultValue("https://api.abuseipdb.com/api/v2") @NotBlank String baseUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("60") @Min(1) @Max(100) int weight,
            @DefaultValue("90") @Min(1) @Max(365) int maxAgeDays,
            @DefaultValue("60") @Min(1) int requestsPerMinute) {

        @Override
        public String toString() {
            return "AbuseIpDb[baseUrl=" + baseUrl + ", configured=" + isSet(apiKey) + "]";
        }
    }

    /**
     * Public API: 4 lookups a minute.
     *
     * @param pointsPerMalicious  score added by each engine that calls the address malicious (capped at 100)
     * @param pointsPerSuspicious score added by each engine that calls it suspicious
     */
    public record VirusTotal(
            @DefaultValue("https://www.virustotal.com/api/v3") @NotBlank String baseUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("40") @Min(1) @Max(100) int weight,
            @DefaultValue("10") @Min(1) @Max(100) int pointsPerMalicious,
            @DefaultValue("5") @Min(0) @Max(100) int pointsPerSuspicious,
            @DefaultValue("4") @Min(1) int requestsPerMinute) {

        @Override
        public String toString() {
            return "VirusTotal[baseUrl=" + baseUrl + ", configured=" + isSet(apiKey) + "]";
        }
    }

    /** GeoLite City web service: location and network only, it never affects the score. */
    public record GeoLite(
            @DefaultValue("https://geolite.info/geoip/v2.1") @NotBlank String baseUrl,
            @DefaultValue("") String accountId,
            @DefaultValue("") String licenseKey,
            @DefaultValue("60") @Min(1) int requestsPerMinute) {

        @Override
        public String toString() {
            return "GeoLite[baseUrl=" + baseUrl + ", configured=" + (isSet(accountId) && isSet(licenseKey)) + "]";
        }
    }

    /**
     * @param ttl        how long a complete result is reused
     * @param partialTtl how long a result is reused when a configured provider failed, so it is asked again soon
     */
    public record Cache(
            @DefaultValue("24h") @NotNull Duration ttl,
            @DefaultValue("10m") @NotNull Duration partialTtl) {
    }

    public record Http(
            @DefaultValue("3s") @NotNull Duration connectTimeout,
            @DefaultValue("5s") @NotNull Duration readTimeout) {
    }

    public record Retry(
            @DefaultValue("2") @Min(1) @Max(10) int maxAttempts,
            @DefaultValue("300ms") @NotNull Duration backoff) {
    }

    public record CircuitBreaker(
            @DefaultValue("50") @Min(1) @Max(100) int failureRatePercent,
            @DefaultValue("5") @Min(1) @Max(100) int minimumCalls,
            @DefaultValue("10") @Min(1) @Max(1000) int windowSize,
            @DefaultValue("60s") @NotNull Duration openDuration) {
    }

    public static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }
}
