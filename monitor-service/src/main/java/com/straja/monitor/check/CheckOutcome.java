package com.straja.monitor.check;

import com.straja.monitor.domain.CheckStatus;

/** The result of probing a target once. */
public record CheckOutcome(CheckStatus status, Integer latencyMs, String message) {

    public static CheckOutcome up(long latencyMs, String message) {
        return new CheckOutcome(CheckStatus.UP, clamp(latencyMs), message);
    }

    public static CheckOutcome degraded(long latencyMs, String message) {
        return new CheckOutcome(CheckStatus.DEGRADED, clamp(latencyMs), message);
    }

    public static CheckOutcome down(Long latencyMs, String message) {
        return new CheckOutcome(CheckStatus.DOWN, latencyMs == null ? null : clamp(latencyMs), message);
    }

    public static CheckOutcome down(Throwable error) {
        String detail = error.getMessage() == null || error.getMessage().isBlank()
                ? error.getClass().getSimpleName()
                : error.getClass().getSimpleName() + ": " + error.getMessage();
        return down(null, detail);
    }

    private static int clamp(long latencyMs) {
        return (int) Math.min(Math.max(latencyMs, 0), Integer.MAX_VALUE);
    }
}
