package com.straja.monitor.api.dto;

import com.straja.monitor.domain.CheckType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Check configuration. Defaults: HTTP port 80 (443 with tls), path "/"; TLS_EXPIRY port 443. TCP requires a port.
 */
public record CheckRequest(
        @NotNull CheckType type,
        @Min(1) @Max(65535) Integer port,
        @Schema(description = "HTTP only", example = "/") @Size(max = 255)
        @Pattern(regexp = "^/[\\x21-\\x7E]*$", message = "must start with / and contain no spaces") String path,
        @Schema(description = "HTTP only: use https", defaultValue = "false") Boolean tls,
        @Schema(example = "10") @NotNull @Min(MIN_INTERVAL_SECONDS) @Max(MAX_INTERVAL_SECONDS) Integer intervalSeconds,
        @Schema(example = "2000") @NotNull @Min(MIN_TIMEOUT_MS) @Max(MAX_TIMEOUT_MS) Integer timeoutMs,
        @Schema(example = "3") @NotNull @Min(1) @Max(MAX_FAILURE_THRESHOLD) Integer failureThreshold,
        @Schema(defaultValue = "true") Boolean enabled) {

    public static final int MIN_INTERVAL_SECONDS = 10;
    public static final int MAX_INTERVAL_SECONDS = 86_400;
    public static final int MIN_TIMEOUT_MS = 100;
    public static final int MAX_TIMEOUT_MS = 30_000;
    public static final int MAX_FAILURE_THRESHOLD = 20;
}
