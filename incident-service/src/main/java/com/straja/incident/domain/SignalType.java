package com.straja.incident.domain;

/** Signals that monitor-service (and later the probe) can raise about an asset. */
public enum SignalType {
    DOWN,
    RECOVERED,
    TLS_EXPIRING,
    /** TODO(phase4): port baseline. */
    NEW_OPEN_PORT
}
