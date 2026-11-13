package com.straja.monitor.domain;

/** Bounds for check configuration, shared by validation and the probes. */
public final class CheckLimits {

    public static final int MIN_INTERVAL_SECONDS = 10;
    public static final int MAX_INTERVAL_SECONDS = 86_400;
    public static final int MIN_TIMEOUT_MS = 100;
    public static final int MAX_TIMEOUT_MS = 30_000;
    public static final int MAX_FAILURE_THRESHOLD = 20;

    private CheckLimits() {
    }
}
