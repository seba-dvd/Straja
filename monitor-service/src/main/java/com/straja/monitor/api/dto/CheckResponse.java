package com.straja.monitor.api.dto;

import java.time.Instant;

import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckStatus;
import com.straja.monitor.domain.CheckType;

public record CheckResponse(
        Long id,
        Long assetId,
        CheckType type,
        Integer port,
        String path,
        boolean tls,
        int intervalSeconds,
        int timeoutMs,
        int failureThreshold,
        boolean enabled,
        CheckStatus currentStatus,
        int consecutiveFailures,
        Instant lastCheckedAt,
        Instant nextRunAt) {

    public static CheckResponse from(Check check) {
        return new CheckResponse(check.getId(), check.getAssetId(), check.getType(), check.getPort(), check.getPath(),
                check.isTls(), check.getIntervalSeconds(), check.getTimeoutMs(), check.getFailureThreshold(),
                check.isEnabled(), check.getCurrentStatus(), check.getConsecutiveFailures(), check.getLastCheckedAt(),
                check.getNextRunAt());
    }
}
