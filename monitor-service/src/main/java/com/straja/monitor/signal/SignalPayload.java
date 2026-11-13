package com.straja.monitor.signal;

import java.time.Instant;

/** Body of {@code POST /internal/incidents/signals}. Each service keeps its own copy of this contract. */
public record SignalPayload(Long assetId, String assetName, Type type, Severity severity, String message,
                            Instant occurredAt) {

    public enum Type {
        DOWN,
        RECOVERED
        // TODO(phase4): TLS_EXPIRING and NEW_OPEN_PORT
    }

    public enum Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }
}
