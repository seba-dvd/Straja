package com.straja.monitor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /** Status of a page of assets, with one query for all their checks. */
    @Transactional(readOnly = true)
    public Page<AssetStatusResponse> statuses(Pageable pageable) {
        Page<Asset> page = assets.findAll(pageable);
        Map<Long, List<Check>> checksByAsset = checks
                .findByAssetIdInOrderById(page.getContent().stream().map(Asset::getId).toList()).stream()
                .collect(Collectors.groupingBy(Check::getAssetId));
        return page.map(asset -> {
            List<Check> assetChecks = checksByAsset.getOrDefault(asset.getId(), List.of());
            return AssetStatusResponse.of(asset, OverallStatus.of(assetChecks), assetChecks);
        });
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
