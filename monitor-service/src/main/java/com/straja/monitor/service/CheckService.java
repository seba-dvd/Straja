package com.straja.monitor.service;

import java.time.Clock;

import com.straja.common.error.BusinessRuleException;
import com.straja.common.error.NotFoundException;
import com.straja.common.security.ActorResolver;
import com.straja.monitor.api.dto.CheckRequest;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckSpec;
import com.straja.monitor.repository.AssetRepository;
import com.straja.monitor.repository.CheckRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckService {

    private static final Logger log = LoggerFactory.getLogger(CheckService.class);

    static final int DEFAULT_HTTP_PORT = 80;
    static final int DEFAULT_HTTPS_PORT = 443;
    static final String DEFAULT_HTTP_PATH = "/";

    private final CheckRepository checks;
    private final AssetRepository assets;
    private final Clock clock;

    public CheckService(CheckRepository checks, AssetRepository assets, Clock clock) {
        this.checks = checks;
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public Check create(Long assetId, CheckRequest request) {
        if (!assets.existsById(assetId)) {
            throw new NotFoundException("Asset", assetId);
        }
        Check check = checks.save(new Check(assetId, normalize(request), clock.instant()));
        log.info("Check {} ({}) on asset {} created by {}", check.getId(), check.getType(), assetId,
                ActorResolver.currentActor());
        return check;
    }

    @Transactional(readOnly = true)
    public Page<Check> listForAsset(Long assetId, Pageable pageable) {
        if (!assets.existsById(assetId)) {
            throw new NotFoundException("Asset", assetId);
        }
        return checks.findByAssetId(assetId, pageable);
    }

    @Transactional(readOnly = true)
    public Check get(Long id) {
        return checks.findById(id).orElseThrow(() -> new NotFoundException("Check", id));
    }

    @Transactional
    public Check update(Long id, CheckRequest request) {
        Check check = get(id);
        check.reconfigure(normalize(request), clock.instant());
        log.info("Check {} updated by {}", id, ActorResolver.currentActor());
        return check;
    }

    @Transactional
    public void delete(Long id) {
        checks.delete(get(id));
        log.info("Check {} deleted by {}", id, ActorResolver.currentActor());
    }

    /** Applies per-type defaults and cross-field rules that Bean Validation cannot express. */
    static CheckSpec normalize(CheckRequest request) {
        boolean tls = Boolean.TRUE.equals(request.tls());
        boolean enabled = request.enabled() == null || request.enabled();
        if (request.timeoutMs() >= request.intervalSeconds() * 1000) {
            throw new BusinessRuleException("timeoutMs must be shorter than the interval");
        }
        return switch (request.type()) {
            case TCP -> {
                if (request.port() == null) {
                    throw new BusinessRuleException("A TCP check requires a port");
                }
                requireNoPath(request);
                yield spec(request, request.port(), null, false, enabled);
            }
            case HTTP -> spec(request,
                    request.port() != null ? request.port() : (tls ? DEFAULT_HTTPS_PORT : DEFAULT_HTTP_PORT),
                    request.path() != null ? request.path() : DEFAULT_HTTP_PATH, tls, enabled);
            case TLS_EXPIRY -> {
                requireNoPath(request);
                yield spec(request, request.port() != null ? request.port() : DEFAULT_HTTPS_PORT, null, true, enabled);
            }
        };
    }

    private static void requireNoPath(CheckRequest request) {
        if (request.path() != null) {
            throw new BusinessRuleException("path is only valid for HTTP checks");
        }
    }

    private static CheckSpec spec(CheckRequest request, int port, String path, boolean tls, boolean enabled) {
        return new CheckSpec(request.type(), port, path, tls, request.intervalSeconds(), request.timeoutMs(),
                request.failureThreshold(), enabled);
    }
}
