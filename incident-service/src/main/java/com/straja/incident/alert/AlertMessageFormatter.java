package com.straja.incident.alert;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

import com.straja.incident.domain.AlertTrigger;
import com.straja.incident.domain.Incident;

/** Builds the plain-text notification for an incident. */
final class AlertMessageFormatter {

    private AlertMessageFormatter() {
    }

    static String format(Incident incident, AlertTrigger trigger, String actor) {
        StringBuilder text = new StringBuilder();
        if (trigger == AlertTrigger.OPENED) {
            text.append("🔴 [").append(incident.getSeverity()).append("] ").append(incident.getTitle());
            text.append("\nIncident #").append(incident.getId()).append(" · ").append(incident.getType());
            text.append("\nOpened ").append(incident.getOpenedAt().truncatedTo(ChronoUnit.SECONDS));
        } else {
            text.append("✅ RESOLVED: ").append(incident.getTitle());
            text.append("\nIncident #").append(incident.getId()).append(" · ").append(incident.getType());
            if (incident.getResolvedAt() != null) {
                text.append("\nOpen for ").append(humanize(Duration.between(incident.getOpenedAt(), incident.getResolvedAt())));
            }
            text.append(" · resolved by ").append(actor);
        }
        if (incident.getMitreTechnique() != null) {
            text.append("\nMITRE ATT&CK ").append(incident.getMitreTechnique());
        }
        return text.toString();
    }

    static String humanize(Duration duration) {
        long seconds = Math.max(0, duration.toSeconds());
        if (seconds < 60) {
            return seconds + "s";
        }
        if (seconds < 3600) {
            return seconds / 60 + "m " + seconds % 60 + "s";
        }
        return seconds / 3600 + "h " + (seconds % 3600) / 60 + "m";
    }
}
