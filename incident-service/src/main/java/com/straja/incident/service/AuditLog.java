package com.straja.incident.service;

import java.time.Clock;

import com.straja.incident.domain.AuditAction;
import com.straja.incident.domain.IncidentEvent;
import com.straja.incident.repository.IncidentEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Appends to the incident audit log. Always part of the transaction that changes the incident. */
@Component
public class AuditLog {

    private final IncidentEventRepository events;
    private final Clock clock;

    public AuditLog(IncidentEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long incidentId, String actor, AuditAction action, String comment) {
        events.save(new IncidentEvent(incidentId, actor, action, comment, clock.instant()));
    }
}
