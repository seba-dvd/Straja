package com.straja.monitor.signal;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.straja.monitor.domain.Asset;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckResult;
import com.straja.monitor.domain.Criticality;
import com.straja.monitor.repository.AssetRepository;
import com.straja.monitor.repository.CheckRepository;
import com.straja.monitor.repository.CheckResultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Compares what the checks say now with what incident-service was last told, and sends the difference:
 * <ul>
 *   <li>an asset with a check at its failure threshold, not yet signaled: DOWN</li>
 *   <li>still DOWN after the repeat interval: DOWN again (incident-service deduplicates it)</li>
 *   <li>signaled DOWN but no failing check any more (or monitoring disabled): RECOVERED</li>
 *   <li>asset deleted: RECOVERED, whatever was signaled last (ignored when there is no open incident)</li>
 * </ul>
 * The stored state changes only after a successful delivery, so a failed send is simply retried on the
 * next run. Deliveries are therefore at-least-once; duplicates are harmless on the receiving side.
 */
@Service
public class SignalReconciler {

    private static final Logger log = LoggerFactory.getLogger(SignalReconciler.class);

    private final CheckRepository checks;
    private final CheckResultRepository results;
    private final AssetRepository assets;
    private final AssetSignalStateRepository states;
    private final DeletedAssetRepository deletedAssets;
    private final IncidentSignalClient client;
    private final SignalProperties properties;
    private final Clock clock;

    public SignalReconciler(CheckRepository checks, CheckResultRepository results, AssetRepository assets,
                            AssetSignalStateRepository states, DeletedAssetRepository deletedAssets,
                            IncidentSignalClient client, SignalProperties properties, Clock clock) {
        this.checks = checks;
        this.results = results;
        this.assets = assets;
        this.states = states;
        this.deletedAssets = deletedAssets;
        this.client = client;
        this.properties = properties;
        this.clock = clock;
    }

    public void reconcile() {
        Instant now = clock.instant();
        Map<Long, List<Check>> failingByAsset = checks.findFailing().stream()
                .collect(Collectors.groupingBy(Check::getAssetId));
        Map<Long, AssetSignalState> signaledDown = states.findBySignaledStatus(AssetSignalState.Status.DOWN).stream()
                .collect(Collectors.toMap(AssetSignalState::getAssetId, Function.identity()));

        failingByAsset.forEach((assetId, failing) -> {
            AssetSignalState state = signaledDown.get(assetId);
            boolean firstTime = state == null;
            if (firstTime || !state.getSignaledAt().plus(properties.repeatInterval()).isAfter(now)) {
                assets.findById(assetId).ifPresent(asset -> deliver(asset, down(asset, failing, now),
                        AssetSignalState.Status.DOWN, now));
            }
        });

        signaledDown.keySet().stream()
                .filter(assetId -> !failingByAsset.containsKey(assetId))
                .forEach(assetId -> assets.findById(assetId).ifPresent(asset -> deliver(asset,
                        recovered(asset, now), AssetSignalState.Status.UP, now)));

        deletedAssets.findAll().forEach(deleted -> {
            if (send(new SignalPayload(deleted.getAssetId(), deleted.getName(), SignalPayload.Type.RECOVERED, null,
                    "The device was deleted", now))) {
                deletedAssets.delete(deleted);
            }
        });
    }

    private void deliver(Asset asset, SignalPayload signal, AssetSignalState.Status newStatus, Instant now) {
        if (!send(signal)) {
            return;
        }
        AssetSignalState state = states.findById(asset.getId())
                .orElseGet(() -> new AssetSignalState(asset.getId(), newStatus, now));
        state.mark(newStatus, now);
        states.save(state);
    }

    private boolean send(SignalPayload signal) {
        try {
            client.send(signal);
        } catch (SignalDeliveryException e) {
            log.warn("Signal {} for asset {} '{}' not delivered, will retry: {}", signal.type(), signal.assetId(),
                    signal.assetName(), e.getMessage());
            return false;
        }
        log.info("Signaled {} for asset {} '{}': {}", signal.type(), signal.assetId(), signal.assetName(),
                signal.message());
        return true;
    }

    private SignalPayload down(Asset asset, List<Check> failing, Instant now) {
        Check worst = failing.stream().max(Comparator.comparingInt(Check::getConsecutiveFailures)).orElseThrow();
        StringBuilder message = new StringBuilder()
                .append(worst.getType()).append(" check")
                .append(worst.getPort() == null ? "" : " on port " + worst.getPort())
                .append(" failed ").append(worst.getConsecutiveFailures()).append(" times in a row");
        results.findFirstByCheckIdOrderByIdDesc(worst.getId()).map(CheckResult::getMessage)
                .ifPresent(last -> message.append(": ").append(last));
        if (failing.size() > 1) {
            message.append(" (").append(failing.size()).append(" checks failing)");
        }
        return new SignalPayload(asset.getId(), asset.getName(), SignalPayload.Type.DOWN,
                severityFor(asset.getCriticality()), truncate(message.toString()), now);
    }

    private static SignalPayload recovered(Asset asset, Instant now) {
        String message = asset.isEnabled() ? "No failing checks any more" : "Monitoring of the asset was disabled";
        return new SignalPayload(asset.getId(), asset.getName(), SignalPayload.Type.RECOVERED, null, message, now);
    }

    /** An outage of a more critical asset is a more severe incident. */
    static SignalPayload.Severity severityFor(Criticality criticality) {
        return switch (criticality) {
            case LOW -> SignalPayload.Severity.MEDIUM;
            case MEDIUM -> SignalPayload.Severity.HIGH;
            case HIGH -> SignalPayload.Severity.CRITICAL;
        };
    }

    private static String truncate(String message) {
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
