package com.straja.intel.repository;

import java.time.Instant;

import com.straja.intel.domain.IndicatorType;
import com.straja.intel.domain.ThreatLookup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ThreatLookupRepository extends JpaRepository<ThreatLookup, Long> {

    Page<ThreatLookup> findByIndicatorType(IndicatorType type, Pageable pageable);

    /** One row per address. An upsert, so two simultaneous lookups of the same address cannot collide. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into threat_lookups (indicator_type, indicator, risk_score, country, asn, network_owner,
                                        sources_json, checked_at, expires_at)
            values ('IP', :ip, :riskScore, :country, :asn, :networkOwner, :sourcesJson, :checkedAt, :expiresAt)
            as fresh
            on duplicate key update risk_score = fresh.risk_score, country = fresh.country, asn = fresh.asn,
                network_owner = fresh.network_owner, sources_json = fresh.sources_json,
                checked_at = fresh.checked_at, expires_at = fresh.expires_at
            """)
    void saveIp(String ip, Integer riskScore, String country, String asn, String networkOwner, String sourcesJson,
                Instant checkedAt, Instant expiresAt);
}
