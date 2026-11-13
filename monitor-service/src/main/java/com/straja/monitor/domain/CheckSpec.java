package com.straja.monitor.domain;

/** Normalized, validated check configuration (defaults already applied). */
public record CheckSpec(
        CheckType type,
        Integer port,
        String path,
        boolean tls,
        int intervalSeconds,
        int timeoutMs,
        int failureThreshold,
        boolean enabled) {
}
