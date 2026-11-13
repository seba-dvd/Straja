package com.straja.intel.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Placeholder so the service, its security and its gateway route can be verified end to end in Phase 1.
 * TODO(phase2): IP/domain reputation providers, risk score, Redis cache.
 */
@RestController
@RequestMapping("/api/intel")
@Tag(name = "Intel", description = "Threat intelligence (Phase 2)")
public class IntelStatusController {

    @GetMapping("/status")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Which intel features are available")
    public IntelStatus status() {
        return new IntelStatus("intel-service", false, "Threat-intel lookups arrive in Phase 2");
    }

    public record IntelStatus(String service, boolean lookupsAvailable, String note) {
    }
}
