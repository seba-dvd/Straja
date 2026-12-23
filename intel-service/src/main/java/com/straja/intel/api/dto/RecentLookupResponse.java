package com.straja.intel.api.dto;

import java.time.Instant;

import com.straja.intel.domain.RiskLevel;
import com.straja.intel.domain.ThreatLookup;

public record RecentLookupResponse(String ip, Integer riskScore, RiskLevel riskLevel, String countryCode, String asn,
                                   String networkOwner, Instant checkedAt) {

    public static RecentLookupResponse from(ThreatLookup lookup) {
        return new RecentLookupResponse(lookup.getIndicator(), lookup.getRiskScore(),
                RiskLevel.of(lookup.getRiskScore()), lookup.getCountry(), lookup.getAsn(), lookup.getNetworkOwner(),
                lookup.getCheckedAt());
    }
}
