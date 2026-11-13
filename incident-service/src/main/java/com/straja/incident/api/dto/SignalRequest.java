package com.straja.incident.api.dto;

import java.time.Instant;

import com.straja.incident.domain.Severity;
import com.straja.incident.domain.SignalType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SignalRequest(
        @NotNull @Positive Long assetId,
        @Schema(example = "demo-nginx") @NotBlank @Size(max = 100) String assetName,
        @NotNull SignalType type,
        @Schema(description = "Defaults per signal type when omitted") Severity severity,
        @Schema(example = "HTTP check on port 80 failed 3 times: ConnectException") @Size(max = 500) String message,
        Instant occurredAt) {
}
