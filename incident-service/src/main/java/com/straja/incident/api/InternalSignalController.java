package com.straja.incident.api;

import com.straja.incident.api.dto.SignalRequest;
import com.straja.incident.api.dto.SignalResponse;
import com.straja.incident.service.SignalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoint. Never routed by the gateway; callers need the machine permission
 * {@code incident.signals} (a Keycloak client role), which no human user has.
 */
@RestController
@RequestMapping("/internal/incidents")
@Tag(name = "Internal", description = "Service-to-service only; not reachable through the gateway")
public class InternalSignalController {

    public static final String SIGNALS_PERMISSION = "PERM_incident.signals";

    private final SignalService signalService;

    public InternalSignalController(SignalService signalService) {
        this.signalService = signalService;
    }

    @PostMapping("/signals")
    @PreAuthorize("hasAuthority('" + SIGNALS_PERMISSION + "')")
    @Operation(summary = "Report DOWN / RECOVERED / TLS_EXPIRING for an asset",
            description = "Idempotent per open incident: repeats of the same problem increment occurrenceCount.")
    public SignalResponse signal(@Valid @RequestBody SignalRequest request) {
        return signalService.handle(request);
    }
}
