package com.straja.incident.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The outcome of one notification attempt for an incident. */
@Entity
@Immutable
@Table(name = "alerts")
public class Alert {

    public static final int MAX_DETAIL_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_id", nullable = false)
    private Long incidentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private AlertChannel channel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "trigger_event", nullable = false, length = 16)
    private AlertTrigger triggerEvent;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private AlertStatus status;

    @Column(length = MAX_DETAIL_LENGTH)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected Alert() {
    }

    public Alert(Long incidentId, AlertChannel channel, AlertTrigger triggerEvent, AlertStatus status, String detail,
                 Instant now) {
        this.incidentId = incidentId;
        this.channel = channel;
        this.triggerEvent = triggerEvent;
        this.status = status;
        this.detail = detail != null && detail.length() > MAX_DETAIL_LENGTH
                ? detail.substring(0, MAX_DETAIL_LENGTH) : detail;
        this.createdAt = now;
        this.sentAt = status == AlertStatus.SENT ? now : null;
    }

    public Long getId() {
        return id;
    }

    public Long getIncidentId() {
        return incidentId;
    }

    public AlertChannel getChannel() {
        return channel;
    }

    public AlertTrigger getTriggerEvent() {
        return triggerEvent;
    }

    public AlertStatus getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
