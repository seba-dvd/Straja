package com.straja.intel.domain;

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

/**
 * The latest lookup of an indicator. Rows are written with an upsert, see {@code ThreatLookupRepository};
 * {@code sources_json} is kept as evidence and is not mapped because no query needs it.
 */
@Entity
@Immutable
@Table(name = "threat_lookups")
public class ThreatLookup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String indicator;

    @Enumerated(EnumType.STRING)
    @Column(name = "indicator_type", nullable = false, length = 16)
    private IndicatorType indicatorType;

    @Column(name = "risk_score")
    private Integer riskScore;

    @Column(length = 2)
    private String country;

    @Column(length = 64)
    private String asn;

    @Column(name = "network_owner")
    private String networkOwner;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    protected ThreatLookup() {
    }

    public Long getId() {
        return id;
    }

    public String getIndicator() {
        return indicator;
    }

    public Integer getRiskScore() {
        return riskScore;
    }

    public String getCountry() {
        return country;
    }

    public String getAsn() {
        return asn;
    }

    public String getNetworkOwner() {
        return networkOwner;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
