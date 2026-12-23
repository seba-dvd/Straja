package com.straja.incident.attack;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.straja.incident.domain.AlertTrigger;
import com.straja.incident.domain.AuditAction;
import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentAlertRequested;
import com.straja.incident.domain.IncidentSource;
import com.straja.incident.repository.IncidentRepository;
import com.straja.incident.service.AuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Opens, repeats and closes the incidents of detection rules: one open incident per rule and attacker. */
@Component
public class AttackIncidents {

    private static final Logger log = LoggerFactory.getLogger(AttackIncidents.class);

    static final String ACTOR = "straja";

    private final IncidentRepository incidents;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final AttackProperties properties;
    private final Clock clock;

    public AttackIncidents(IncidentRepository incidents, AuditLog audit, ApplicationEventPublisher events,
                           AttackProperties properties, Clock clock) {
        this.incidents = incidents;
        this.audit = audit;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /** Part of the caller's transaction, so events and the incident they cause are stored together or not at all. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void raise(Rule rule, AttackSource source, String ip, String evidence) {
        Instant now = clock.instant();
        IncidentSource incidentSource = source.incidentSource();
        Optional<Incident> open = incidents.findOpenForUpdate(Incident.attackDedupKey(rule.id(), incidentSource, ip));
        if (open.isPresent()) {
            Incident incident = open.get();
            // An attack can match many times a second. Not every match is worth a line in the audit log.
            if (incident.getLastSeenAt().isBefore(now.minus(properties.repeatAfter()))) {
                incident.recordOccurrence(null, now);
                audit.record(incident.getId(), ACTOR, AuditAction.DEDUPLICATED, evidence);
            }
            return;
        }
        String title = (source == AttackSource.SIMULATION ? "Practice: " : "") + rule.title() + " from " + ip;
        Incident incident = incidents.saveAndFlush(Incident.openAttack(incidentSource, rule.id(), ip, rule.severity(),
                title, rule.mitre(), now));
        audit.record(incident.getId(), ACTOR, AuditAction.OPENED, evidence);
        if (rule.sendsMessage()) {
            events.publishEvent(new IncidentAlertRequested(incident.getId(), AlertTrigger.OPENED, ACTOR));
        }
        log.info("Incident {} opened by rule {} for {}", incident.getId(), rule.id(), ip);
    }

    @Transactional
    public int closeQuiet() {
        Instant quietSince = clock.instant().minus(properties.quietAfter());
        List<Incident> quiet = incidents.findQuietAttacksForUpdate(quietSince);
        quiet.forEach(incident -> close(incident, "Nothing more from this address"));
        return quiet.size();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void closePractice() {
        incidents.findUnresolvedForUpdate(IncidentSource.SIMULATION)
                .forEach(incident -> close(incident, "The practice data was removed"));
    }

    private void close(Incident incident, String reason) {
        incident.resolve(clock.instant());
        audit.record(incident.getId(), ACTOR, AuditAction.AUTO_RESOLVED, reason);
    }
}
