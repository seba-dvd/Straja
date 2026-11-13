package com.straja.monitor.domain;

import java.util.Collection;

/** Asset-level status derived from its checks. */
public enum OverallStatus {
    /** Every check that has run is UP. */
    UP,
    /** Something is off but not confirmed: a DEGRADED check, or a DOWN check still under its failure threshold. */
    DEGRADED,
    /** At least one check has reached its failure threshold. */
    DOWN,
    /** No enabled check has produced a result yet. */
    UNKNOWN;

    public static OverallStatus of(Collection<Check> checks) {
        boolean anyFailing = false;
        boolean anyDegraded = false;
        boolean anyUp = false;
        for (Check check : checks) {
            if (!check.isEnabled() || check.getCurrentStatus() == null) {
                continue;
            }
            if (check.isFailing()) {
                anyFailing = true;
            } else if (check.getCurrentStatus() != CheckStatus.UP) {
                anyDegraded = true;
            } else {
                anyUp = true;
            }
        }
        if (anyFailing) {
            return DOWN;
        }
        if (anyDegraded) {
            return DEGRADED;
        }
        return anyUp ? UP : UNKNOWN;
    }
}
