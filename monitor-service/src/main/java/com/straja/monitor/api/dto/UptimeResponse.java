package com.straja.monitor.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record UptimeResponse(
        Long assetId,
        @Schema(example = "24h") String window,
        Instant from,
        Instant to,
        @Schema(description = "Share of results that were not DOWN, two decimals. Null when there are no results.",
                example = "99.87") Double uptimePercent,
        long totalResults,
        long downResults) {
}
