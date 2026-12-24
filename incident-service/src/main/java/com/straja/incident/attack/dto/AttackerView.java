package com.straja.incident.attack.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record AttackerView(
        String ip,
        @Schema(description = "ISO 3166-1 alpha-2; null until the address was looked up", nullable = true) String countryCode,
        @Schema(nullable = true) String networkOwner,
        @Schema(description = "0 to 100; null when not known", nullable = true) Integer riskScore,
        long events,
        Instant lastSeenAt) {
}
