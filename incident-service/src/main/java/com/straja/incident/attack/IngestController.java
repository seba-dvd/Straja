package com.straja.incident.attack;

import com.straja.incident.attack.dto.IngestRequest;
import com.straja.incident.attack.dto.IngestResponse;
import com.straja.incident.service.ConflictRetry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Receives events from the honeypot. Needs the machine permission {@code events.ingest}, which no human user has.
 * Everything sent here counts as honeypot data: the sender cannot choose another source.
 */
@RestController
@RequestMapping("/api/ingest")
@Tag(name = "Ingest", description = "For the honeypot shipper only")
public class IngestController {

    public static final String INGEST_PERMISSION = "PERM_events.ingest";

    private final AttackWriter writer;
    private final AttackProperties properties;

    public IngestController(AttackWriter writer, AttackProperties properties) {
        this.writer = writer;
        this.properties = properties;
    }

    @PostMapping("/events")
    @PreAuthorize("hasAuthority('" + INGEST_PERMISSION + "')")
    @Operation(summary = "Send a batch of honeypot events",
            description = "All or nothing. A batch can be sent again safely: known event keys are ignored.")
    public IngestResponse ingest(@Valid @RequestBody IngestRequest request) {
        if (!properties.ingestEnabled()) {
            // 503, not 4xx: the shipper keeps its events and tries again later.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The honeypot is not set up. Set HONEYPOT_CLIENT_SECRET and start Straja again.");
        }
        var events = request.events().stream().map(IngestRequest.Item::toEvent).toList();
        return ConflictRetry.run(() -> writer.ingest(AttackSource.HONEYPOT, events));
    }
}
