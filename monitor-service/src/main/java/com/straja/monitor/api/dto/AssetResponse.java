package com.straja.monitor.api.dto;

import java.time.Instant;

import com.straja.monitor.domain.Asset;
import com.straja.monitor.domain.AssetLocation;
import com.straja.monitor.domain.AssetType;
import com.straja.monitor.domain.Criticality;

public record AssetResponse(
        Long id,
        String name,
        String host,
        AssetType type,
        Criticality criticality,
        AssetLocation location,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt) {

    public static AssetResponse from(Asset asset) {
        return new AssetResponse(asset.getId(), asset.getName(), asset.getHost(), asset.getType(),
                asset.getCriticality(), asset.getLocation(), asset.isEnabled(), asset.getCreatedAt(), asset.getUpdatedAt());
    }
}
