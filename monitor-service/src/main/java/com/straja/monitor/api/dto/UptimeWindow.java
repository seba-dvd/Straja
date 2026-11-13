package com.straja.monitor.api.dto;

import java.time.Duration;

/** Query-parameter values accepted by the uptime endpoint. */
public enum UptimeWindow {
    H24("24h", Duration.ofHours(24)),
    D7("7d", Duration.ofDays(7)),
    D30("30d", Duration.ofDays(30));

    private final String label;
    private final Duration duration;

    UptimeWindow(String label, Duration duration) {
        this.label = label;
        this.duration = duration;
    }

    public String label() {
        return label;
    }

    public Duration duration() {
        return duration;
    }

    public static UptimeWindow fromLabel(String label) {
        for (UptimeWindow window : values()) {
            if (window.label.equalsIgnoreCase(label.trim())) {
                return window;
            }
        }
        throw new IllegalArgumentException("Unknown window '" + label + "'; use 24h, 7d or 30d");
    }
}
