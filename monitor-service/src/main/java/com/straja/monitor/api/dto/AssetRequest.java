package com.straja.monitor.api.dto;

import com.straja.monitor.domain.AssetLocation;
import com.straja.monitor.domain.AssetType;
import com.straja.monitor.domain.Criticality;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AssetRequest(
        @Schema(example = "demo-nginx") @NotBlank @Size(max = 100) String name,
        @Schema(description = "Hostname or IP. Must be on the monitor allowlist.", example = "demo-nginx")
        @NotBlank @Size(max = 253) @Pattern(regexp = HOST_PATTERN, message = "must be a hostname or IP address") String host,
        @NotNull AssetType type,
        @NotNull Criticality criticality,
        @NotNull AssetLocation location,
        @Schema(defaultValue = "true") Boolean enabled) {

    /** Hostnames, IPv4 and IPv6 literals; no scheme, port or path. */
    static final String HOST_PATTERN = "^[A-Za-z0-9]([A-Za-z0-9.:-]*[A-Za-z0-9])?$";

    public boolean enabledOrDefault() {
        return enabled == null || enabled;
    }
}
