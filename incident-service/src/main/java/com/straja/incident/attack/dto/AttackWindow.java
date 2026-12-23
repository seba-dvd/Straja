package com.straja.incident.attack.dto;

import java.time.Duration;

/** Query-parameter values accepted by the attack summary. */
public enum AttackWindow {
    H24("24h", Duration.ofHours(24), Duration.ofHours(1)),
    D7("7d", Duration.ofDays(7), Duration.ofHours(6)),
    D30("30d", Duration.ofDays(30), Duration.ofDays(1));

    private final String label;
    private final Duration duration;
    private final Duration bucket;

    AttackWindow(String label, Duration duration, Duration bucket) {
        this.label = label;
        this.duration = duration;
        this.bucket = bucket;
    }

    public Duration duration() {
        return duration;
    }

    public Duration bucket() {
        return bucket;
    }

    public static AttackWindow fromLabel(String label) {
        for (AttackWindow window : values()) {
            if (window.label.equalsIgnoreCase(label.trim())) {
                return window;
            }
        }
        throw new IllegalArgumentException("Unknown window '" + label + "'; use 24h, 7d or 30d");
    }
}
