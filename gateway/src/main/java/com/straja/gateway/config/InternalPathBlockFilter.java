package com.straja.gateway.config;

import java.util.Locale;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Service-to-service endpoints live under {@code /internal/**} and must never be reachable from outside.
 * No route points there, and the security rules deny unknown paths anyway; this filter answers first with
 * a plain 404 so the gateway does not even reveal that such paths exist.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalPathBlockFilter implements WebFilter {

    static final String INTERNAL_PREFIX = "/internal";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (isInternal(exchange.getRequest().getPath().pathWithinApplication().value())) {
            exchange.getResponse().setStatusCode(HttpStatus.NOT_FOUND);
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }

    static boolean isInternal(String path) {
        String normalized = path.toLowerCase(Locale.ROOT).replaceAll("/{2,}", "/");
        return normalized.equals(INTERNAL_PREFIX) || normalized.startsWith(INTERNAL_PREFIX + "/")
                || normalized.contains("/internal/") || normalized.endsWith("/internal");
    }
}
