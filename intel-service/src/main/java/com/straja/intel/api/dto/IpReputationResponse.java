package com.straja.intel.api.dto;

import java.time.Instant;
import java.util.List;

import com.straja.intel.domain.IpReputation;
import com.straja.intel.domain.RiskLevel;
import com.straja.intel.domain.SourceResult;
import com.straja.intel.service.ReputationService;
import io.swagger.v3.oas.annotations.media.Schema;

public record IpReputationResponse(
        String ip,
        @Schema(description = "0 (harmless) to 100 (malicious); null when no scoring provider answered",
                nullable = true) Integer riskScore,
        RiskLevel riskLevel,
        @Schema(description = "ISO 3166-1 alpha-2", nullable = true) String countryCode,
        @Schema(example = "AS15169", nullable = true) String asn,
        @Schema(nullable = true) String networkOwner,
        @Schema(description = "One entry per provider; the contributions add up to the risk score")
        List<SourceResult> sources,
        Instant checkedAt,
        Instant expiresAt,
        @Schema(description = "True when the answer came from the cache") boolean cached) {

    public static IpReputationResponse from(ReputationService.Lookup lookup) {
        IpReputation r = lookup.reputation();
        return new IpReputationResponse(r.ip(), r.riskScore(), r.riskLevel(), r.countryCode(), r.asn(),
                r.networkOwner(), r.sources(), r.checkedAt(), r.expiresAt(), lookup.cached());
    }
}
