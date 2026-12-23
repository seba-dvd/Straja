package com.straja.monitor.api.dto;

import java.time.Instant;
import java.util.List;

import com.straja.monitor.domain.Asset;
import com.straja.monitor.domain.AssetLocation;
import com.straja.monitor.domain.AssetType;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckStatus;
import com.straja.monitor.domain.CheckType;
import com.straja.monitor.domain.Criticality;
import com.straja.monitor.domain.OverallStatus;

public record AssetStatusResponse(
        Long assetId,
        String name,
        String host,
        AssetType type,
        Criticality criticality,
        AssetLocation location,
        boolean enabled,
        OverallStatus overall,
        List<CheckStatusView> checks) {

    public static AssetStatusResponse of(Asset asset, OverallStatus overall, List<Check> checks) {
        return new AssetStatusResponse(asset.getId(), asset.getName(), asset.getHost(), asset.getType(),
                asset.getCriticality(), asset.getLocation(), asset.isEnabled(), overall,
                checks.stream().map(CheckStatusView::from).toList());
    }

    public record CheckStatusView(
            Long checkId,
            CheckType type,
            Integer port,
            String path,
            boolean enabled,
            CheckStatus currentStatus,
            int consecutiveFailures,
            int failureThreshold,
            boolean failing,
            Instant lastCheckedAt) {

        static CheckStatusView from(Check check) {
            return new CheckStatusView(check.getId(), check.getType(), check.getPort(), check.getPath(),
                    check.isEnabled(), check.getCurrentStatus(), check.getConsecutiveFailures(),
                    check.getFailureThreshold(), check.isFailing(), check.getLastCheckedAt());
        }
    }
}
