package com.straja.monitor.api.dto;

import java.time.Duration;

/** Query-parameter values accepted by the uptime and latency endpoints. */
public enum UptimeWindow {
    H1("1h", Duration.ofHours(1), Duration.ofMinutes(1)),
    H24("24h", Duration.ofHours(24), Duration.ofMinutes(15)),
    D7("7d", Duration.ofDays(7), Duration.ofHours(2)),
    D30("30d", Duration.ofDays(30), Duration.ofHours(8));

    private final String label;
    private final Duration duration;
    private final Duration bucket;

    UptimeWindow(String label, Duration duration, Duration bucket) {
        this.label = label;
        this.duration = duration;
        this.bucket = bucket;
    }

    public String label() {
        return label;
    }

    public Duration duration() {
        return duration;
    }

    /** Bucket width for time series: every window gives at most about 100 points. */
    public Duration bucket() {
        return bucket;
    }

    public static UptimeWindow fromLabel(String label) {
        for (UptimeWindow window : values()) {
            if (window.label.equalsIgnoreCase(label.trim())) {
                return window;
            }
        }
        throw new IllegalArgumentException("Unknown window '" + label + "'; use 1h, 24h, 7d or 30d");
    }
}
