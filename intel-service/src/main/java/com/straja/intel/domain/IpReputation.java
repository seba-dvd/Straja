package com.straja.intel.domain;

import java.time.Instant;
import java.util.List;

/** The merged answer about one address. This is also what the cache stores. */
public record IpReputation(String ip, Integer riskScore, String countryCode, String asn, String networkOwner,
                           List<SourceResult> sources, Instant checkedAt, Instant expiresAt) {

    public RiskLevel riskLevel() {
        return RiskLevel.of(riskScore);
    }
}
