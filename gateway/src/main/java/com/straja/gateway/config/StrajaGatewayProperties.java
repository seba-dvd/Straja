package com.straja.gateway.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("straja.gateway")
public record StrajaGatewayProperties(@Valid @DefaultValue RateLimit rateLimit) {

    /**
     * Token bucket per caller (user, or client IP when anonymous).
     *
     * @param replenishRate tokens added per second (the sustained request rate)
     * @param burstCapacity bucket size (how many requests may arrive at once)
     */
    public record RateLimit(
            @DefaultValue("20") @Min(1) @Max(10_000) int replenishRate,
            @DefaultValue("40") @Min(1) @Max(10_000) int burstCapacity) {
    }
}
