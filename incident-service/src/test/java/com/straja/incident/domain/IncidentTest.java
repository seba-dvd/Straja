package com.straja.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import com.straja.common.error.ConflictException;
import org.junit.jupiter.api.Test;

class IncidentTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void opensWithOneOccurrenceAndAssetScopedDedupKey() {
        Incident incident = open();

        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(incident.getOccurrenceCount()).isEqualTo(1);
        assertThat(incident.getDedupKey()).isEqualTo("7:ASSET_DOWN");
        assertThat(incident.getOpenedAt()).isEqualTo(T0);
        assertThat(incident.getLastSeenAt()).isEqualTo(T0);
    }

    @Test
    void dedupKeyDiffersPerAssetAndType() {
        assertThat(Incident.dedupKey(7L, IncidentType.ASSET_DOWN))
                .isNotEqualTo(Incident.dedupKey(8L, IncidentType.ASSET_DOWN))
                .isNotEqualTo(Incident.dedupKey(7L, IncidentType.TLS_EXPIRING));
    }

    @Test
    void repeatIncrementsCountAndLastSeenAndEscalatesSeverity() {
        Incident incident = open();

        incident.recordOccurrence(Severity.LOW, T0.plusSeconds(60));
        assertThat(incident.getSeverity()).isEqualTo(Severity.HIGH);

        incident.recordOccurrence(Severity.CRITICAL, T0.plusSeconds(120));
        assertThat(incident.getOccurrenceCount()).isEqualTo(3);
        assertThat(incident.getLastSeenAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(incident.getSeverity()).isEqualTo(Severity.CRITICAL);
        assertThat(incident.getOpenedAt()).isEqualTo(T0);
    }

    @Test
    void openToAcknowledgedToResolved() {
        Incident incident = open();

        incident.acknowledge(T0.plusSeconds(10));
        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.ACKNOWLEDGED);
        assertThat(incident.getAckedAt()).isEqualTo(T0.plusSeconds(10));

        incident.resolve(T0.plusSeconds(20));
        assertThat(incident.isResolved()).isTrue();
        assertThat(incident.getResolvedAt()).isEqualTo(T0.plusSeconds(20));
    }

    @Test
    void openCanBeResolvedDirectly() {
        Incident incident = open();
        incident.resolve(T0.plusSeconds(5));

        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(incident.getAckedAt()).isNull();
    }

    @Test
    void acknowledgedIncidentStillAcceptsOccurrences() {
        Incident incident = open();
        incident.acknowledge(T0);
        incident.recordOccurrence(null, T0.plusSeconds(30));

        assertThat(incident.getOccurrenceCount()).isEqualTo(2);
        assertThat(incident.getStatus()).isEqualTo(IncidentStatus.ACKNOWLEDGED);
    }

    @Test
    void invalidTransitionsAreRejected() {
        Incident acknowledged = open();
        acknowledged.acknowledge(T0);
        assertThatThrownBy(() -> acknowledged.acknowledge(T0)).isInstanceOf(ConflictException.class);

        Incident resolved = open();
        resolved.resolve(T0);
        assertThatThrownBy(() -> resolved.resolve(T0)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> resolved.acknowledge(T0)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> resolved.recordOccurrence(null, T0)).isInstanceOf(ConflictException.class);
    }

    private static Incident open() {
        return Incident.open(7L, "demo-nginx", IncidentSource.MONITOR, IncidentType.ASSET_DOWN, Severity.HIGH,
                "Asset demo-nginx is DOWN", null, T0);
    }
}
