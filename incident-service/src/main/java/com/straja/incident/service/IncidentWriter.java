package com.straja.incident.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import com.straja.common.error.BusinessRuleException;
import com.straja.incident.api.dto.SignalRequest;
import com.straja.incident.api.dto.SignalResponse;
import com.straja.incident.domain.AlertTrigger;
import com.straja.incident.domain.AuditAction;
import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentAlertRequested;
import com.straja.incident.domain.IncidentSource;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;
import com.straja.incident.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies one signal in one transaction: open, deduplicate or auto-resolve, plus the audit entry.
 * Concurrent duplicates are resolved by the caller retrying (see {@link SignalService}).
 */
@Component
public class IncidentWriter {

    private static final Logger log = LoggerFactory.getLogger(IncidentWriter.class);

    private final IncidentRepository incidents;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public IncidentWriter(IncidentRepository incidents, AuditLog audit, ApplicationEventPublisher events, Clock clock) {
        this.incidents = incidents;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    // READ_COMMITTED: no gap locks, so two "first" signals do not deadlock; the loser fails on the unique key.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SignalResponse apply(SignalRequest signal, String actor) {
        return switch (signal.type()) {
            case DOWN -> raise(signal, actor, IncidentType.ASSET_DOWN, Severity.HIGH,
                    "Asset " + signal.assetName() + " is DOWN");
            case TLS_EXPIRING -> raise(signal, actor, IncidentType.TLS_EXPIRING, Severity.MEDIUM,
                    "TLS certificate of " + signal.assetName() + " is expiring");
            case RECOVERED -> recover(signal, actor);
            case NEW_OPEN_PORT -> throw new BusinessRuleException(
                    "NEW_OPEN_PORT signals are not supported yet"); // TODO(phase4): port baseline, MITRE T1046
        };
    }

    private SignalResponse raise(SignalRequest signal, String actor, IncidentType type, Severity defaultSeverity,
                                 String title) {
        Instant now = clock.instant();
        Severity severity = signal.severity() != null ? signal.severity() : defaultSeverity;
        Optional<Incident> open = incidents.findOpenForUpdate(Incident.dedupKey(signal.assetId(), type));
        if (open.isPresent()) {
            Incident incident = open.get();
            incident.recordOccurrence(signal.severity(), now);
            audit.record(incident.getId(), actor, AuditAction.DEDUPLICATED, occurrenceComment(incident, signal));
            return new SignalResponse(incident.getId(), SignalResponse.Action.DEDUPLICATED);
        }
        // saveAndFlush: a concurrent duplicate must fail here (unique open_dedup_key), inside this transaction.
        Incident incident = incidents.saveAndFlush(Incident.open(signal.assetId(), signal.assetName(),
                IncidentSource.MONITOR, type, severity, title, null, now));
        audit.record(incident.getId(), actor, AuditAction.OPENED, signal.message());
        events.publishEvent(new IncidentAlertRequested(incident.getId(), AlertTrigger.OPENED, actor));
        log.info("Incident {} opened: {} [{}] by {}", incident.getId(), title, severity, actor);
        return new SignalResponse(incident.getId(), SignalResponse.Action.OPENED);
    }

    private SignalResponse recover(SignalRequest signal, String actor) {
        Optional<Incident> open = incidents.findOpenForUpdate(
                Incident.dedupKey(signal.assetId(), IncidentType.ASSET_DOWN));
        if (open.isEmpty()) {
            return new SignalResponse(null, SignalResponse.Action.IGNORED);
        }
        Incident incident = open.get();
        incident.resolve(clock.instant());
        audit.record(incident.getId(), actor, AuditAction.AUTO_RESOLVED,
                signal.message() != null ? signal.message() : "Asset recovered");
        events.publishEvent(new IncidentAlertRequested(incident.getId(), AlertTrigger.RESOLVED, actor));
        log.info("Incident {} auto-resolved by {}", incident.getId(), actor);
        return new SignalResponse(incident.getId(), SignalResponse.Action.RESOLVED);
    }

    private static String occurrenceComment(Incident incident, SignalRequest signal) {
        String prefix = "Occurrence #" + incident.getOccurrenceCount();
        return signal.message() != null ? prefix + ": " + signal.message() : prefix;
    }
}
