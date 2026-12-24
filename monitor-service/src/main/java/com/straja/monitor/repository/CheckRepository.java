package com.straja.monitor.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.straja.monitor.domain.Check;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CheckRepository extends JpaRepository<Check, Long> {

    Page<Check> findByAssetId(Long assetId, Pageable pageable);

    List<Check> findByAssetId(Long assetId);

    List<Check> findByAssetIdInOrderById(Collection<Long> assetIds);

    List<Check> findByEnabledTrueAndNextRunAtLessThanEqual(Instant now);

    /** Enabled checks of enabled assets whose failure streak has reached the threshold. */
    @Query("""
            select c from Check c join Asset a on a.id = c.assetId
            where c.enabled = true and a.enabled = true and c.consecutiveFailures >= c.failureThreshold
            """)
    List<Check> findFailing();
}
