package com.straja.monitor.config;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param allowedTargets hostnames (exact match) and CIDR ranges that may be checked. Only assets we own.
 *                       An empty list means nothing can be monitored.
 */
@Validated
@ConfigurationProperties("straja.monitor")
public record MonitorProperties(@NotNull @DefaultValue List<String> allowedTargets) {
}
