package com.straja.incident.attack;

import java.nio.file.Path;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param ingestEnabled accept events from the honeypot; off until its client secret is set
 * @param rulesDir      folder with the detection rules (YAML)
 * @param retention     events older than this are deleted
 * @param quietAfter    an attack incident closes itself when its rule has not matched for this long
 * @param repeatAfter   a rule that keeps matching is added to its open incident at most this often
 */
@Validated
@ConfigurationProperties("straja.attacks")
public record AttackProperties(
        @DefaultValue("false") Boolean ingestEnabled,
        @DefaultValue("../rules") @NotNull Path rulesDir,
        @DefaultValue("90d") @NotNull Duration retention,
        @DefaultValue("24h") @NotNull Duration quietAfter,
        @DefaultValue("5m") @NotNull Duration repeatAfter,
        @DefaultValue @Valid Enrichment enrichment) {

    /** Compose passes an empty text while the secret is not set, which binds to null. That means off. */
    public AttackProperties {
        ingestEnabled = Boolean.TRUE.equals(ingestEnabled);
    }

    /**
     * @param enabled      ask intel-service about attacking addresses; off until incident-service has a client secret
     * @param perRun       addresses looked up per run, which keeps the free provider quotas alive during a flood
     * @param refreshAfter an address that comes back is looked up again after this long
     */
    public record Enrichment(
            @DefaultValue("false") Boolean enabled,
            @DefaultValue("http://localhost:8082") @NotBlank String intelServiceUrl,
            @DefaultValue("3") @Min(1) @Max(50) int perRun,
            @DefaultValue("7d") @NotNull Duration refreshAfter,
            @DefaultValue("2s") @NotNull Duration connectTimeout,
            @DefaultValue("20s") @NotNull Duration readTimeout) {

        public Enrichment {
            enabled = Boolean.TRUE.equals(enabled);
        }

        /** Name of the OAuth2 client registration used for the client-credentials token. */
        static final String CLIENT_REGISTRATION_ID = "intel-service";
    }
}
