package com.straja.monitor.config;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param allowedTargets        hostnames (exact match) and CIDR ranges that may be checked. Only assets we own.
 *                              An empty list means nothing can be monitored.
 * @param degradedLatencyRatio  a check is DEGRADED when its latency reaches this share of its timeout
 * @param tlsWarningDays        TLS_EXPIRY checks are DEGRADED when the certificate expires within this many days
 * @param resultsRetention      check results older than this are purged nightly
 * @param scheduler             scheduler settings
 */
@Validated
@ConfigurationProperties("straja.monitor")
public record MonitorProperties(
        @NotNull @DefaultValue List<String> allowedTargets,
        @DefaultValue("0.5") @DecimalMin("0.1") @DecimalMax("1.0") double degradedLatencyRatio,
        @DefaultValue("14") @Min(1) @Max(365) int tlsWarningDays,
        @DefaultValue("30d") @NotNull Duration resultsRetention,
        @Valid @DefaultValue Scheduler scheduler) {

    /**
     * @param enabled             run checks automatically (tests turn this off and trigger runs by hand)
     * @param tick                how often due checks are claimed
     * @param maxConcurrentChecks upper bound on checks probing at the same time
     * @param purgeCron           when old results are deleted
     */
    public record Scheduler(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("1s") @NotNull Duration tick,
            @DefaultValue("50") @Min(1) @Max(1000) int maxConcurrentChecks,
            @DefaultValue("0 15 3 * * *") @NotNull String purgeCron) {
    }
}
