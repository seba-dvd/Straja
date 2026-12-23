package com.straja.monitor.api.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Results of one check aggregated into fixed time buckets; at most about 100 points per window. */
public record LatencySeriesResponse(
        Long checkId,
        @Schema(example = "24h") String window,
        Instant from,
        Instant to,
        @Schema(description = "Width of a bucket", example = "900") long bucketSeconds,
        @Schema(description = "Oldest first. Buckets without results are left out.") List<Point> points) {

    public record Point(
            @Schema(description = "Start of the bucket") Instant at,
            @Schema(description = "Mean latency of the results that were not DOWN; null when all were DOWN")
            Double avgLatencyMs,
            Integer maxLatencyMs,
            long totalResults,
            long downResults) {
    }
}
