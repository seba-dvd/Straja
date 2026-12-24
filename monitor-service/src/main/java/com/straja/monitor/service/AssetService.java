package com.straja.monitor.service;

import java.time.Clock;

import com.straja.common.error.BusinessRuleException;
import com.straja.common.error.ConflictException;
import com.straja.common.error.NotFoundException;
import com.straja.common.security.ActorResolver;
import com.straja.monitor.api.dto.AssetRequest;
import com.straja.monitor.domain.Asset;
import com.straja.monitor.repository.AssetRepository;
import com.straja.monitor.signal.DeletedAsset;
import com.straja.monitor.signal.DeletedAssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetService {

    private static final Logger log = LoggerFactory.getLogger(AssetService.class);

    private final AssetRepository assets;
    private final DeletedAssetRepository deletedAssets;
    private final TargetAllowlist allowlist;
    private final Clock clock;

    public AssetService(AssetRepository assets, DeletedAssetRepository deletedAssets, TargetAllowlist allowlist,
                        Clock clock) {
        this.assets = assets;
        this.deletedAssets = deletedAssets;
        this.allowlist = allowlist;
        this.clock = clock;
    }

    @Transactional
    public Asset create(AssetRequest request) {
        requireAllowed(request.host());
        if (assets.existsByNameIgnoreCase(request.name())) {
            throw new ConflictException("An asset named '" + request.name() + "' already exists");
        }
        Asset asset = assets.save(new Asset(request.name(), request.host(), request.type(), request.criticality(),
                request.location(), request.enabledOrDefault(), clock.instant()));
        log.info("Asset {} '{}' ({}) created by {}", asset.getId(), asset.getName(), asset.getHost(),
                ActorResolver.currentActor());
        return asset;
    }

    @Transactional(readOnly = true)
    public Page<Asset> list(Pageable pageable) {
        return assets.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Asset get(Long id) {
        return assets.findById(id).orElseThrow(() -> new NotFoundException("Asset", id));
    }

    @Transactional
    public Asset update(Long id, AssetRequest request) {
        Asset asset = get(id);
        requireAllowed(request.host());
        if (assets.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw new ConflictException("An asset named '" + request.name() + "' already exists");
        }
        asset.update(request.name(), request.host(), request.type(), request.criticality(), request.location(),
                request.enabledOrDefault(), clock.instant());
        log.info("Asset {} updated by {}", id, ActorResolver.currentActor());
        return asset;
    }

    @Transactional
    public void delete(Long id) {
        Asset asset = get(id);
        // Checks, results and signal state are removed by ON DELETE CASCADE.
        assets.delete(asset);
        // The reconciler tells incident-service, which closes an incident that is still open.
        deletedAssets.save(new DeletedAsset(id, asset.getName(), clock.instant()));
        log.info("Asset {} '{}' deleted by {}", id, asset.getName(), ActorResolver.currentActor());
    }

    private void requireAllowed(String host) {
        if (!allowlist.isAllowed(host)) {
            throw new BusinessRuleException("Straja is not allowed to check '" + host + "' yet. If you own it, add it to "
                    + "the allowlist (MONITOR_ALLOWED_TARGETS in the .env file) and start Straja again.");
        }
    }
}
