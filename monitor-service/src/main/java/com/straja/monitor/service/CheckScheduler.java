package com.straja.monitor.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.straja.monitor.check.CheckExecutor;
import com.straja.monitor.check.CheckOutcome;
import com.straja.monitor.config.MonitorProperties;
import com.straja.monitor.domain.Asset;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckType;
import com.straja.monitor.repository.AssetRepository;
import com.straja.monitor.repository.CheckRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Claims due checks and probes each on its own virtual thread. A check never runs twice at the same time
 * (in-flight set), and at most {@code maxConcurrentChecks} probes are active together.
 * Single-instance by design; TODO(phase5): lease rows if monitor-service is ever scaled out.
 */
@Service
public class CheckScheduler {

    private static final Logger log = LoggerFactory.getLogger(CheckScheduler.class);

    private final CheckRepository checks;
    private final AssetRepository assets;
    private final TargetAllowlist allowlist;
    private final CheckRunService runService;
    private final Map<CheckType, CheckExecutor> executors;
    private final Clock clock;
    private final Semaphore permits;
    private final ExecutorService virtualThreads = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public CheckScheduler(CheckRepository checks, AssetRepository assets, TargetAllowlist allowlist,
                          CheckRunService runService, List<CheckExecutor> executors, MonitorProperties properties,
                          Clock clock) {
        this.checks = checks;
        this.assets = assets;
        this.allowlist = allowlist;
        this.runService = runService;
        this.executors = executors.stream().collect(Collectors.toUnmodifiableMap(CheckExecutor::type, Function.identity()));
        this.clock = clock;
        this.permits = new Semaphore(properties.scheduler().maxConcurrentChecks());
    }

    /** Runs every due check once. The future completes when all of them have been recorded. */
    public CompletableFuture<Void> runDueChecks() {
        List<Check> due = checks.findByEnabledTrueAndNextRunAtLessThanEqual(clock.instant()).stream()
                .filter(check -> !inFlight.contains(check.getId()))
                .toList();
        if (due.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        Map<Long, Asset> assetsById = assets.findAllById(due.stream().map(Check::getAssetId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Asset::getId, Function.identity()));

        List<CompletableFuture<Void>> runs = new ArrayList<>(due.size());
        for (Check check : due) {
            Asset asset = assetsById.get(check.getAssetId());
            if (asset == null || !asset.isEnabled()) {
                runService.reschedule(check.getId());
                continue;
            }
            if (!inFlight.add(check.getId())) {
                continue;
            }
            runs.add(CompletableFuture.runAsync(() -> run(check, asset), virtualThreads)
                    .whenComplete((ignored, error) -> inFlight.remove(check.getId())));
        }
        return CompletableFuture.allOf(runs.toArray(CompletableFuture[]::new));
    }

    private void run(Check check, Asset asset) {
        try {
            // The allowlist is enforced again right before probing, in case it changed since the asset was saved.
            if (!allowlist.isAllowed(asset.getHost())) {
                log.warn("Skipping check {}: host '{}' of asset {} is not on the allowlist", check.getId(),
                        asset.getHost(), asset.getId());
                runService.reschedule(check.getId());
                return;
            }
            CheckExecutor executor = executors.get(check.getType());
            CheckOutcome outcome;
            permits.acquire();
            try {
                outcome = executor.execute(asset.getHost(), check);
            } finally {
                permits.release();
            }
            runService.record(check.getId(), outcome).ifPresent(updated -> log.debug(
                    "Check {} ({} {}): {} [{}] streak={}", updated.getId(), updated.getType(), asset.getHost(),
                    outcome.status(), outcome.message(), updated.getConsecutiveFailures()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.error("Check {} failed unexpectedly", check.getId(), e);
        }
    }

    @PreDestroy
    void shutdown() {
        virtualThreads.shutdownNow();
    }
}
