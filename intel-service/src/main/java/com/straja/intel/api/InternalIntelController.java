package com.straja.intel.api;

import com.straja.intel.api.dto.IpReputationResponse;
import com.straja.intel.service.ReputationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service lookups: incident-service asks about attacking addresses. Never routed by the gateway. */
@RestController
@RequestMapping("/internal/intel")
@Tag(name = "Internal", description = "Service-to-service only; not reachable through the gateway")
public class InternalIntelController {

    public static final String LOOKUP_PERMISSION = "PERM_intel.lookup";

    private final ReputationService reputationService;

    public InternalIntelController(ReputationService reputationService) {
        this.reputationService = reputationService;
    }

    @GetMapping("/ip/{ip}")
    @PreAuthorize("hasAuthority('" + LOOKUP_PERMISSION + "')")
    @Operation(summary = "Risk score of a public IP address", description = "Same answer and cache as /api/intel/ip/{ip}.")
    public IpReputationResponse ip(@PathVariable String ip) {
        return IpReputationResponse.from(reputationService.lookup(ip));
    }
}
