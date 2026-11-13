package com.straja.monitor.signal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The last asset-level status that incident-service has confirmed receiving (ADR 0003).
 * It only changes after a successful delivery, which makes signaling at-least-once without an outbox.
 */
@Entity
@Table(name = "asset_signal_state")
public class AssetSignalState {

    public enum Status {
        UP, DOWN
    }

    @Id
    @Column(name = "asset_id")
    private Long assetId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "signaled_status", nullable = false, length = 16)
    private Status signaledStatus;

    @Column(name = "signaled_at", nullable = false)
    private Instant signaledAt;

    protected AssetSignalState() {
    }

    public AssetSignalState(Long assetId, Status status, Instant now) {
        this.assetId = assetId;
        mark(status, now);
    }

    public void mark(Status status, Instant now) {
        this.signaledStatus = status;
        this.signaledAt = now;
    }

    public Long getAssetId() {
        return assetId;
    }

    public Status getSignaledStatus() {
        return signaledStatus;
    }

    public Instant getSignaledAt() {
        return signaledAt;
    }
}
