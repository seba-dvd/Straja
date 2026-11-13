package com.straja.monitor.domain;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A periodic probe of one asset. Besides its configuration it carries runtime state
 * (current status, consecutive failures, next run) so the scheduler survives restarts (ADR 0003).
 */
@Entity
@Table(name = "checks")
public class Check {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_id", nullable = false, updatable = false)
    private Long assetId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private CheckType type;

    private Integer port;

    @Column(length = 255)
    private String path;

    @Column(nullable = false)
    private boolean tls;

    @Column(name = "interval_seconds", nullable = false)
    private int intervalSeconds;

    @Column(name = "timeout_ms", nullable = false)
    private int timeoutMs;

    @Column(name = "failure_threshold", nullable = false)
    private int failureThreshold;

    @Column(nullable = false)
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "current_status", length = 16)
    private CheckStatus currentStatus;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "next_run_at", nullable = false)
    private Instant nextRunAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Check() {
    }

    public Check(Long assetId, CheckSpec spec, Instant now) {
        this.assetId = assetId;
        this.createdAt = now;
        reconfigure(spec, now);
    }

    /** Applies a new configuration; the check runs as soon as possible and its failure streak restarts. */
    public void reconfigure(CheckSpec spec, Instant now) {
        this.type = spec.type();
        this.port = spec.port();
        this.path = spec.path();
        this.tls = spec.tls();
        this.intervalSeconds = spec.intervalSeconds();
        this.timeoutMs = spec.timeoutMs();
        this.failureThreshold = spec.failureThreshold();
        this.enabled = spec.enabled();
        this.consecutiveFailures = 0;
        this.nextRunAt = now;
    }

    /** Records the outcome of one run and schedules the next one. */
    public void recordOutcome(CheckStatus status, Instant checkedAt) {
        this.currentStatus = status;
        this.consecutiveFailures = status == CheckStatus.DOWN ? consecutiveFailures + 1 : 0;
        this.lastCheckedAt = checkedAt;
        this.nextRunAt = checkedAt.plus(Duration.ofSeconds(intervalSeconds));
    }

    /** A run that did not happen: schedule the next one without touching status or streak. */
    public void skip(Instant now) {
        this.nextRunAt = now.plus(Duration.ofSeconds(intervalSeconds));
    }

    /** DOWN for alerting purposes only once the failure streak reaches the threshold. */
    public boolean isFailing() {
        return consecutiveFailures >= failureThreshold;
    }

    public Long getId() {
        return id;
    }

    public Long getAssetId() {
        return assetId;
    }

    public CheckType getType() {
        return type;
    }

    public Integer getPort() {
        return port;
    }

    public String getPath() {
        return path;
    }

    public boolean isTls() {
        return tls;
    }

    public int getIntervalSeconds() {
        return intervalSeconds;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public int getFailureThreshold() {
        return failureThreshold;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public CheckStatus getCurrentStatus() {
        return currentStatus;
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    public Instant getNextRunAt() {
        return nextRunAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
