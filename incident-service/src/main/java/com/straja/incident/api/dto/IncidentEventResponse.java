package com.straja.incident.api.dto;

import java.time.Instant;

import com.straja.incident.domain.AuditAction;
import com.straja.incident.domain.IncidentEvent;

public record IncidentEventResponse(Long id, Long incidentId, String actor, AuditAction action, String comment,
                                    Instant createdAt) {

    public static IncidentEventResponse from(IncidentEvent event) {
        return new IncidentEventResponse(event.getId(), event.getIncidentId(), event.getActor(), event.getAction(),
                event.getComment(), event.getCreatedAt());
    }
}
