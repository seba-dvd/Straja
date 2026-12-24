package com.straja.incident.domain;

import java.time.Instant;

import com.straja.common.error.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An incident and its lifecycle: OPEN → ACKNOWLEDGED → RESOLVED, or OPEN → RESOLVED.
 * At most one unresolved incident exists per {@code dedupKey} (enforced by the database, ADR 0005).
 */
@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_id", updatable = false)
    private Long assetId;

    @Column(name = "asset_name", length = 100)
    private String assetName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16, updatable = false)
    private IncidentSource source;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 32, updatable = false)
    private IncidentType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private IncidentStatus status;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "dedup_key", nullable = false, length = 128, updatable = false)
    private String dedupKey;

    /** Database-generated: equals {@code dedupKey} while unresolved, NULL afterwards. Read-only here. */
    @Column(name = "open_dedup_key", insertable = false, updatable = false)
    private String openDedupKey;

    @Column(name = "mitre_technique", length = 16)
    private String mitreTechnique;

    /** The attacker, for incidents opened by a detection rule. */
    @Column(name = "src_ip", length = 45, updatable = false)
    private String srcIp;

    @Column(name = "rule_id", length = 64, updatable = false)
    private String ruleId;

    @Column(name = "occurrence_count", nullable = false)
    private int occurrenceCount;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "acked_at")
    private Instant ackedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    private long version;

    protected Incident() {
    }

    private Incident(Long assetId, String assetName, IncidentSource source, IncidentType type, Severity severity,
                     String title, String dedupKey, String mitreTechnique, Instant now) {
        this.assetId = assetId;
        this.assetName = assetName;
        this.source = source;
        this.type = type;
        this.severity = severity;
        this.status = IncidentStatus.OPEN;
        this.title = title;
        this.dedupKey = dedupKey;
        this.mitreTechnique = mitreTechnique;
        this.occurrenceCount = 1;
        this.openedAt = now;
        this.lastSeenAt = now;
    }

    public static Incident open(Long assetId, String assetName, IncidentSource source, IncidentType type,
                                Severity severity, String title, String mitreTechnique, Instant now) {
        return new Incident(assetId, assetName, source, type, severity, title, dedupKey(assetId, type),
                mitreTechnique, now);
    }

    /** Opened by a detection rule about one attacking address. */
    public static Incident openAttack(IncidentSource source, String ruleId, String srcIp, Severity severity,
                                      String title, String mitreTechnique, Instant now) {
        Incident incident = new Incident(null, null, source, IncidentType.ATTACK, severity, title,
                attackDedupKey(ruleId, source, srcIp), mitreTechnique, now);
        incident.srcIp = srcIp;
        incident.ruleId = ruleId;
        return incident;
    }

    public static String attackDedupKey(String ruleId, IncidentSource source, String srcIp) {
        return ruleId + ":" + source + ":" + srcIp;
    }

    public static String dedupKey(Long assetId, IncidentType type) {
        return assetId + ":" + type;
    }

    /** The same problem was reported again while the incident is still open. */
    public void recordOccurrence(Severity reportedSeverity, Instant now) {
        requireUnresolved("record an occurrence on");
        occurrenceCount++;
        lastSeenAt = now;
        if (reportedSeverity != null && reportedSeverity.compareTo(severity) > 0) {
            severity = reportedSeverity;
        }
    }

    public void acknowledge(Instant now) {
        if (status != IncidentStatus.OPEN) {
            throw new ConflictException("Incident " + id + " is " + status + "; only OPEN incidents can be acknowledged");
        }
        status = IncidentStatus.ACKNOWLEDGED;
        ackedAt = now;
    }

    public void resolve(Instant now) {
        requireUnresolved("resolve");
        status = IncidentStatus.RESOLVED;
        resolvedAt = now;
    }

    public boolean isResolved() {
        return status == IncidentStatus.RESOLVED;
    }

    private void requireUnresolved(String operation) {
        if (isResolved()) {
            throw new ConflictException("Cannot " + operation + " incident " + id + ": it is already RESOLVED");
        }
    }

    public Long getId() {
        return id;
    }

    public Long getAssetId() {
        return assetId;
    }

    public String getAssetName() {
        return assetName;
    }

    public IncidentSource getSource() {
        return source;
    }

    public IncidentType getType() {
        return type;
    }

    public Severity getSeverity() {
        return severity;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public String getMitreTechnique() {
        return mitreTechnique;
    }

    public String getSrcIp() {
        return srcIp;
    }

    public String getRuleId() {
        return ruleId;
    }

    public int getOccurrenceCount() {
        return occurrenceCount;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getAckedAt() {
        return ackedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
