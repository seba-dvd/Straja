package com.straja.monitor.api.dto;

import java.time.Instant;

import com.straja.monitor.domain.CheckResult;
import com.straja.monitor.domain.CheckStatus;

public record CheckResultResponse(
        Long id,
        Long checkId,
        CheckStatus status,
        Integer latencyMs,
        String message,
        Instant checkedAt) {

    public static CheckResultResponse from(CheckResult result) {
        return new CheckResultResponse(result.getId(), result.getCheckId(), result.getStatus(), result.getLatencyMs(),
                result.getMessage(), result.getCheckedAt());
    }
}
