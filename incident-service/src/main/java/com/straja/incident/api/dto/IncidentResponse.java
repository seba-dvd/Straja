package com.straja.incident.api.dto;

import java.time.Instant;

import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentSource;
import com.straja.incident.domain.IncidentStatus;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;

public record IncidentResponse(
        Long id,
        Long assetId,
        String assetName,
        IncidentSource source,
        IncidentType type,
        Severity severity,
        IncidentStatus status,
        String title,
        String dedupKey,
        String mitreTechnique,
        String srcIp,
        String ruleId,
        int occurrenceCount,
        Instant openedAt,
        Instant lastSeenAt,
        Instant ackedAt,
        Instant resolvedAt) {

    public static IncidentResponse from(Incident incident) {
        return new IncidentResponse(incident.getId(), incident.getAssetId(), incident.getAssetName(),
                incident.getSource(), incident.getType(), incident.getSeverity(), incident.getStatus(),
                incident.getTitle(), incident.getDedupKey(), incident.getMitreTechnique(),
                incident.getSrcIp(), incident.getRuleId(),
                incident.getOccurrenceCount(), incident.getOpenedAt(), incident.getLastSeenAt(),
                incident.getAckedAt(), incident.getResolvedAt());
    }
}
