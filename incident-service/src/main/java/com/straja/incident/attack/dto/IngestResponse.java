package com.straja.incident.attack.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record IngestResponse(
        @Schema(description = "Events stored") int stored,
        @Schema(description = "Events known already, or older than the retention time") int ignored) {
}
