package com.straja.monitor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.straja.common.error.NotFoundException;
import com.straja.monitor.api.dto.AssetStatusResponse;
import com.straja.monitor.api.dto.UptimeResponse;
import com.straja.monitor.api.dto.UptimeWindow;
import com.straja.monitor.domain.Asset;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckStatus;
import com.straja.monitor.domain.OverallStatus;
import com.straja.monitor.domain.Uptime;
import com.straja.monitor.repository.AssetRepository;
import com.straja.monitor.repository.CheckRepository;
import com.straja.monitor.repository.CheckResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetStatusService {

    private final AssetRepository assets;
    private final CheckRepository checks;
    private final CheckResultRepository results;
    private final Clock clock;

    public AssetStatusService(AssetRepository assets, CheckRepository checks, CheckResultRepository results,
                              Clock clock) {
        this.assets = assets;
        this.checks = checks;
        this.results = results;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AssetStatusResponse status(Long assetId) {
        Asset asset = assets.findById(assetId).orElseThrow(() -> new NotFoundException("Asset", assetId));
        List<Check> assetChecks = checks.findByAssetId(assetId);
        return AssetStatusResponse.of(asset, OverallStatus.of(assetChecks), assetChecks);
    }

    @Transactional(readOnly = true)
    public UptimeResponse uptime(Long assetId, UptimeWindow window) {
        if (!assets.existsById(assetId)) {
            throw new NotFoundException("Asset", assetId);
        }
        Instant to = clock.instant();
        Instant from = to.minus(window.duration());
        long total = 0;
        long down = 0;
        for (CheckResultRepository.StatusCount count : results.countByStatusForAsset(assetId, from, to)) {
            total += count.getCount();
            if (count.getStatus() == CheckStatus.DOWN) {
                down += count.getCount();
            }
        }
        return new UptimeResponse(assetId, window.label(), from, to, Uptime.percent(total, down), total, down);
    }
}
