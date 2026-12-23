package com.straja.incident.domain;

public enum IncidentSource {
    HONEYPOT, PROBE, MONITOR,
    /** A practice run started from the dashboard; never a real attack. */
    SIMULATION
}
