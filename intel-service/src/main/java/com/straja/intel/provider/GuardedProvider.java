package com.straja.intel.provider;

import java.time.Duration;
import java.util.function.Supplier;

import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.PublicIp;
import com.straja.intel.domain.SourceResult;
import com.straja.intel.domain.SourceStatus;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A provider behind its own rate limiter, retry and circuit breaker, so one slow or broken source never
 * takes the others down. It never throws: every outcome becomes a {@link SourceResult} people can read.
 */
public class GuardedProvider {

    private static final Logger log = LoggerFactory.getLogger(GuardedProvider.class);

    private final IntelProvider provider;
    private final RateLimiter rateLimiter;
    private final Retry retry;
    private final CircuitBreaker circuitBreaker;

    public GuardedProvider(IntelProvider provider, IntelProperties properties) {
        this.provider = provider;
        String name = provider.source().name();
        this.rateLimiter = RateLimiter.of(name, RateLimiterConfig.custom()
                .limitForPeriod(provider.requestsPerMinute())
                .limitRefreshPeriod(Duration.ofMinutes(1))
                .timeoutDuration(Duration.ZERO)
                .build());
        this.retry = Retry.of(name, RetryConfig.custom()
                .maxAttempts(properties.retry().maxAttempts())
                .waitDuration(properties.retry().backoff())
                .retryOnException(e -> e instanceof ProviderException failure && failure.isRetryable())
                .build());
        this.circuitBreaker = CircuitBreaker.of(name, CircuitBreakerConfig.custom()
                .slidingWindowSize(properties.circuitBreaker().windowSize())
                .minimumNumberOfCalls(properties.circuitBreaker().minimumCalls())
                .failureRateThreshold(properties.circuitBreaker().failureRatePercent())
                .waitDurationInOpenState(properties.circuitBreaker().openDuration())
                .ignoreExceptions(RequestNotPermitted.class)
                .build());
    }

    public IntelProvider provider() {
        return provider;
    }

    public Answer lookup(PublicIp ip) {
        if (!provider.isConfigured()) {
            return failed(SourceStatus.NOT_CONFIGURED, "No API key is set.");
        }
        Supplier<Finding> call = RateLimiter.decorateSupplier(rateLimiter, () -> provider.lookup(ip));
        try {
            Finding finding = CircuitBreaker.decorateSupplier(circuitBreaker, Retry.decorateSupplier(retry, call)).get();
            return new Answer(new SourceResult(provider.source(),
                    finding.known() ? SourceStatus.OK : SourceStatus.NO_DATA,
                    finding.score(), provider.weight(), null, finding.detail()), finding);
        } catch (RequestNotPermitted e) {
            return failed(SourceStatus.FAILED, "Not asked: Straja's own limit of " + provider.requestsPerMinute()
                    + " lookups a minute was reached.");
        } catch (CallNotPermittedException e) {
            return failed(SourceStatus.FAILED, "Not asked: it failed several times and is paused for a moment.");
        } catch (ProviderException e) {
            log.warn("{} lookup failed: {}", provider.source(), e.getMessage());
            return failed(SourceStatus.FAILED, e.getMessage());
        } catch (RuntimeException e) {
            // Only the type: the text of an unexpected exception could contain the key.
            log.error("{} lookup failed unexpectedly: {}", provider.source(), e.getClass().getName());
            return failed(SourceStatus.FAILED, "Unexpected error.");
        }
    }

    private Answer failed(SourceStatus status, String detail) {
        return new Answer(new SourceResult(provider.source(), status, null, provider.weight(), null, detail),
                Finding.unknown(detail));
    }

    public record Answer(SourceResult result, Finding finding) {
    }
}
