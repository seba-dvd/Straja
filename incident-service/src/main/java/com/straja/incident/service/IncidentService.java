package com.straja.incident.service;

import java.time.Clock;

import com.straja.common.error.NotFoundException;
import com.straja.common.security.ActorResolver;
import com.straja.incident.domain.Alert;
import com.straja.incident.domain.AlertTrigger;
import com.straja.incident.domain.AuditAction;
import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentAlertRequested;
import com.straja.incident.domain.IncidentEvent;
import com.straja.incident.domain.IncidentStatus;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;
import com.straja.incident.repository.AlertRepository;
import com.straja.incident.repository.IncidentEventRepository;
import com.straja.incident.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and analyst-driven lifecycle changes. Every change writes an audit entry in the same transaction. */
@Service
public class IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentService.class);

    private final IncidentRepository incidents;
    private final IncidentEventRepository incidentEvents;
    private final AlertRepository alerts;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public IncidentService(IncidentRepository incidents, IncidentEventRepository incidentEvents,
                           AlertRepository alerts, AuditLog audit, ApplicationEventPublisher events, Clock clock) {
        this.incidents = incidents;
        this.incidentEvents = incidentEvents;
        this.alerts = alerts;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Incident> search(IncidentStatus status, Severity severity, IncidentType type, Long assetId,
                                 Pageable pageable) {
        return incidents.search(status, severity, type, assetId, pageable);
    }

    @Transactional(readOnly = true)
    public Incident get(Long id) {
        return incidents.findById(id).orElseThrow(() -> new NotFoundException("Incident", id));
    }

    /** Locks the row so a lifecycle change and a concurrent signal for the same incident do not interleave. */
    private Incident getForUpdate(Long id) {
        return incidents.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Incident", id));
    }

    @Transactional
    public Incident acknowledge(Long id, String comment) {
        Incident incident = getForUpdate(id);
        String actor = ActorResolver.currentActor();
        incident.acknowledge(clock.instant());
        audit.record(id, actor, AuditAction.ACKNOWLEDGED, comment);
        log.info("Incident {} acknowledged by {}", id, actor);
        return incident;
    }

    @Transactional
    public Incident resolve(Long id, String comment) {
        Incident incident = getForUpdate(id);
        String actor = ActorResolver.currentActor();
        incident.resolve(clock.instant());
        audit.record(id, actor, AuditAction.RESOLVED, comment);
        // Quiet attack rules never announced the incident, so its end is no news either.
        if (incident.getType() != IncidentType.ATTACK || alerts.existsByIncidentId(id)) {
            events.publishEvent(new IncidentAlertRequested(id, AlertTrigger.RESOLVED, actor));
        }
        log.info("Incident {} resolved by {}", id, actor);
        return incident;
    }

    @Transactional
    public IncidentEvent comment(Long id, String comment) {
        get(id);
        return incidentEvents.save(new IncidentEvent(id, ActorResolver.currentActor(), AuditAction.COMMENTED, comment,
                clock.instant()));
    }

    @Transactional(readOnly = true)
    public Page<IncidentEvent> events(Long id, Pageable pageable) {
        get(id);
        return incidentEvents.findByIncidentId(id, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Alert> alerts(Long id, Pageable pageable) {
        get(id);
        return alerts.findByIncidentId(id, pageable);
    }
}
