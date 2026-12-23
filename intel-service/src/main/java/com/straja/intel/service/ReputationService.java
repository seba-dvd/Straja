package com.straja.intel.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.IndicatorType;
import com.straja.intel.domain.IntelSource;
import com.straja.intel.domain.IpReputation;
import com.straja.intel.domain.PublicIp;
import com.straja.intel.domain.RiskScore;
import com.straja.intel.domain.SourceResult;
import com.straja.intel.domain.SourceStatus;
import com.straja.intel.domain.ThreatLookup;
import com.straja.intel.provider.Finding;
import com.straja.intel.provider.GuardedProvider;
import com.straja.intel.provider.IntelProvider;
import com.straja.intel.repository.ThreatLookupRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Asks every configured provider at the same time and merges the answers into one explained score. */
@Service
public class ReputationService {

    private static final int MAX_OWNER_LENGTH = 255;

    private final List<GuardedProvider> providers;
    private final ReputationCache cache;
    private final ThreatLookupRepository lookups;
    private final IntelProperties.Cache cacheProperties;
    private final JsonMapper json;
    private final Clock clock;

    public ReputationService(List<IntelProvider> providers, ReputationCache cache, ThreatLookupRepository lookups,
                             IntelProperties properties, JsonMapper json, Clock clock) {
        this.providers = providers.stream()
                .sorted(Comparator.comparing(IntelProvider::source))
                .map(provider -> new GuardedProvider(provider, properties))
                .toList();
        this.cache = cache;
        this.lookups = lookups;
        this.cacheProperties = properties.cache();
        this.json = json;
        this.clock = clock;
    }

    public record Lookup(IpReputation reputation, boolean cached) {
    }

    public Lookup lookup(String address) {
        PublicIp ip = PublicIp.parse(address);
        List<IntelSource> configured = configuredSources();
        String cacheKey = configured.stream().map(Enum::name).collect(Collectors.joining("+"));
        Optional<IpReputation> hit = configured.isEmpty() ? Optional.empty() : cache.find(cacheKey, ip.value());
        if (hit.isPresent()) {
            return new Lookup(hit.get(), true);
        }

        List<GuardedProvider.Answer> answers = askAll(ip);
        boolean anyFailed = answers.stream().anyMatch(answer -> answer.result().status() == SourceStatus.FAILED);
        boolean anyAnswered = answers.stream().anyMatch(answer -> answered(answer.result()));
        Duration ttl = anyFailed ? cacheProperties.partialTtl() : cacheProperties.ttl();
        RiskScore score = RiskScore.of(answers.stream().map(GuardedProvider.Answer::result).toList());
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        IpReputation reputation = new IpReputation(ip.value(), score.value(),
                first(answers, Finding::countryCode), first(answers, Finding::asn),
                first(answers, Finding::networkOwner), score.sources(), now, now.plus(ttl));
        // When nobody answered there is nothing to remember, and an earlier real result must not be overwritten.
        if (anyAnswered) {
            cache.put(cacheKey, reputation, ttl);
            lookups.saveIp(reputation.ip(), reputation.riskScore(), reputation.countryCode(), reputation.asn(),
                    reputation.networkOwner(), json.writeValueAsString(reputation.sources()),
                    reputation.checkedAt(), reputation.expiresAt());
        }
        return new Lookup(reputation, false);
    }

    public Page<ThreatLookup> recent(Pageable pageable) {
        return lookups.findByIndicatorType(IndicatorType.IP, pageable);
    }

    public List<IntelSource> configuredSources() {
        return providers.stream().map(GuardedProvider::provider).filter(IntelProvider::isConfigured)
                .map(IntelProvider::source).toList();
    }

    private List<GuardedProvider.Answer> askAll(PublicIp ip) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<GuardedProvider.Answer>> pending = providers.stream()
                    .map(provider -> executor.submit(() -> provider.lookup(ip))).toList();
            executor.shutdown();
            return pending.stream().map(ReputationService::await).toList();
        }
    }

    private static GuardedProvider.Answer await(Future<GuardedProvider.Answer> pending) {
        try {
            return pending.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the intel providers");
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException("Intel provider failed", e.getCause());
        }
    }

    private static boolean answered(SourceResult result) {
        return result.status() == SourceStatus.OK || result.status() == SourceStatus.NO_DATA;
    }

    /** GeoLite is the best source for location and network, so it is asked first; the others fill the gaps. */
    private static String first(List<GuardedProvider.Answer> answers, Function<Finding, String> field) {
        return answers.stream()
                .sorted(Comparator.comparing(answer -> answer.result().source() != IntelSource.GEOLITE))
                .map(answer -> field.apply(answer.finding()))
                .filter(Objects::nonNull).map(String::strip).filter(value -> !value.isEmpty())
                .map(value -> value.length() > MAX_OWNER_LENGTH ? value.substring(0, MAX_OWNER_LENGTH) : value)
                .findFirst().orElse(null);
    }
}
