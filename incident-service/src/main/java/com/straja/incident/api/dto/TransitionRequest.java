package com.straja.incident.api.dto;

import com.straja.incident.domain.IncidentEvent;
import jakarta.validation.constraints.Size;

/** Optional body for ack / resolve. */
public record TransitionRequest(@Size(max = IncidentEvent.MAX_COMMENT_LENGTH) String comment) {
}
