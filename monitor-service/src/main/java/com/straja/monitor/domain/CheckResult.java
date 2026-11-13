package com.straja.monitor.domain;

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

@Entity
@Table(name = "check_results")
public class CheckResult {

    public static final int MAX_MESSAGE_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "check_id", nullable = false, updatable = false)
    private Long checkId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16, updatable = false)
    private CheckStatus status;

    @Column(name = "latency_ms", updatable = false)
    private Integer latencyMs;

    @Column(length = MAX_MESSAGE_LENGTH, updatable = false)
    private String message;

    @Column(name = "checked_at", nullable = false, updatable = false)
    private Instant checkedAt;

    protected CheckResult() {
    }

    public CheckResult(Long checkId, CheckStatus status, Integer latencyMs, String message, Instant checkedAt) {
        this.checkId = checkId;
        this.status = status;
        this.latencyMs = latencyMs;
        this.message = message != null && message.length() > MAX_MESSAGE_LENGTH
                ? message.substring(0, MAX_MESSAGE_LENGTH) : message;
        this.checkedAt = checkedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getCheckId() {
        return checkId;
    }

    public CheckStatus getStatus() {
        return status;
    }

    public Integer getLatencyMs() {
        return latencyMs;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
