package com.straja.gateway.config;

import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/**
 * Redis-backed rate limiting for every route (see {@code default-filters} in application.yml).
 * If Redis is unreachable the limiter lets requests through: availability over strictness.
 * TODO(phase5): an IP-based limit in front of authentication (Caddy), so anonymous floods are throttled too.
 */
@Configuration(proxyBeanMethods = false)
public class RateLimitConfig {

    private static final int TOKENS_PER_REQUEST = 1;

    @Bean
    RedisRateLimiter redisRateLimiter(StrajaGatewayProperties properties) {
        return new RedisRateLimiter(properties.rateLimit().replenishRate(), properties.rateLimit().burstCapacity(),
                TOKENS_PER_REQUEST);
    }

    /** One bucket per authenticated user; anonymous requests (docs, health) share a bucket per client IP. */
    @Bean
    KeyResolver principalOrIpKeyResolver() {
        return exchange -> exchange.getPrincipal()
                .map(principal -> "user:" + principal.getName())
                .switchIfEmpty(Mono.fromSupplier(() -> {
                    InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
                    return "ip:" + (remote != null && remote.getAddress() != null
                            ? remote.getAddress().getHostAddress() : "unknown");
                }));
    }
}
