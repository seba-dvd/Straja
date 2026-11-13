package com.straja.incident.api.dto;

import java.time.Instant;

import com.straja.incident.domain.Alert;
import com.straja.incident.domain.AlertChannel;
import com.straja.incident.domain.AlertStatus;
import com.straja.incident.domain.AlertTrigger;

public record AlertResponse(Long id, Long incidentId, AlertChannel channel, AlertTrigger trigger, AlertStatus status,
                            String detail, Instant createdAt, Instant sentAt) {

    public static AlertResponse from(Alert alert) {
        return new AlertResponse(alert.getId(), alert.getIncidentId(), alert.getChannel(), alert.getTriggerEvent(),
                alert.getStatus(), alert.getDetail(), alert.getCreatedAt(), alert.getSentAt());
    }
}
