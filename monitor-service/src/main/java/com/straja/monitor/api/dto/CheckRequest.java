package com.straja.monitor.api.dto;

import com.straja.monitor.domain.CheckLimits;
import com.straja.monitor.domain.CheckType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Check configuration. Defaults: HTTP port 80 (443 with tls), path "/"; TLS_EXPIRY port 443. TCP requires a port.
 * PING takes neither port nor path.
 */
public record CheckRequest(
        @NotNull CheckType type,
        @Min(1) @Max(65535) Integer port,
        @Schema(description = "HTTP only", example = "/") @Size(max = 255)
        @Pattern(regexp = "^/[\\x21-\\x7E]*$", message = "must start with / and contain no spaces") String path,
        @Schema(description = "HTTP only: use https", defaultValue = "false") Boolean tls,
        @Schema(example = "10") @NotNull @Min(CheckLimits.MIN_INTERVAL_SECONDS) @Max(CheckLimits.MAX_INTERVAL_SECONDS) Integer intervalSeconds,
        @Schema(example = "2000") @NotNull @Min(CheckLimits.MIN_TIMEOUT_MS) @Max(CheckLimits.MAX_TIMEOUT_MS) Integer timeoutMs,
        @Schema(example = "3") @NotNull @Min(1) @Max(CheckLimits.MAX_FAILURE_THRESHOLD) Integer failureThreshold,
        @Schema(defaultValue = "true") Boolean enabled) {
}
