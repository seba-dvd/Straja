package com.straja.incident.attack;

import com.straja.incident.domain.IncidentSource;

/** Where attack events come from. Practice data is always kept apart from real attacks. */
public enum AttackSource {
    HONEYPOT, SIMULATION;

    IncidentSource incidentSource() {
        return IncidentSource.valueOf(name());
    }
}
