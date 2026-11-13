package com.straja.monitor.signal;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled            send signals to incident-service (off in tests that do not need it)
 * @param incidentServiceUrl base URL of incident-service on the internal network
 * @param repeatInterval     while an asset stays DOWN, DOWN is sent again this often (increments occurrence_count)
 * @param breakerOpenDuration how long to stop calling incident-service after repeated failures
 */
@Validated
@ConfigurationProperties("straja.monitor.signals")
public record SignalProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("http://localhost:8083") @NotBlank String incidentServiceUrl,
        @DefaultValue("5m") @NotNull Duration repeatInterval,
        @DefaultValue("2s") @NotNull Duration connectTimeout,
        @DefaultValue("5s") @NotNull Duration readTimeout,
        @DefaultValue("15s") @NotNull Duration breakerOpenDuration) {

    /** Name of the OAuth2 client registration used for the client-credentials token. */
    public static final String CLIENT_REGISTRATION_ID = "incident-service";
}
