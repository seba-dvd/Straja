package com.straja.intel.domain;

public enum RiskLevel {
    UNKNOWN,
    LOW,
    MEDIUM,
    HIGH;

    private static final int MEDIUM_FROM = 25;
    /** Also the "known-malicious IP" threshold of the Phase 3 detection rules. */
    private static final int HIGH_FROM = 75;

    /** No score means nobody could judge the address, which is not the same as harmless. */
    public static RiskLevel of(Integer score) {
        if (score == null) {
            return UNKNOWN;
        }
        if (score >= HIGH_FROM) {
            return HIGH;
        }
        return score >= MEDIUM_FROM ? MEDIUM : LOW;
    }
}
