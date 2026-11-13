package com.straja.incident.domain;

/** Published inside the transaction that opened or resolved an incident; handled after commit. */
public record IncidentAlertRequested(Long incidentId, AlertTrigger trigger, String actor) {
}
