package com.straja.monitor.domain;

/**
 * Result-based availability: the share of stored results that were not DOWN (DEGRADED counts as up).
 * This is not time-weighted; checks with shorter intervals weigh more. Good enough for a dashboard figure.
 */
public final class Uptime {

    private Uptime() {
    }

    /** @return the percentage with two decimals, or {@code null} when there are no results */
    public static Double percent(long totalResults, long downResults) {
        if (totalResults <= 0) {
            return null;
        }
        long up = Math.max(0, totalResults - downResults);
        return Math.round(10_000.0 * up / totalResults) / 100.0;
    }
}
