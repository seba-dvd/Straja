package com.straja.monitor.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.straja.monitor.domain.CheckResult;
import com.straja.monitor.domain.CheckStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CheckResultRepository extends JpaRepository<CheckResult, Long> {

    Page<CheckResult> findByCheckIdAndCheckedAtBetween(Long checkId, Instant from, Instant to, Pageable pageable);

    Optional<CheckResult> findFirstByCheckIdOrderByIdDesc(Long checkId);

    @Query("""
            select r.status as status, count(r) as count
            from CheckResult r join Check c on c.id = r.checkId
            where c.assetId = :assetId and r.checkedAt between :from and :to
            group by r.status
            """)
    List<StatusCount> countByStatusForAsset(@Param("assetId") Long assetId, @Param("from") Instant from,
                                            @Param("to") Instant to);

    /**
     * Aggregates results into buckets aligned to the epoch. checked_at is stored in UTC, so the literal below is the
     * epoch regardless of the session time zone.
     */
    @Query(nativeQuery = true, value = """
            select timestampdiff(second, '1970-01-01 00:00:00', r.checked_at) div :bucketSeconds as bucket,
                   avg(case when r.status <> 'DOWN' then r.latency_ms end) as avgLatencyMs,
                   max(case when r.status <> 'DOWN' then r.latency_ms end) as maxLatencyMs,
                   count(*) as total,
                   count(case when r.status = 'DOWN' then 1 end) as down
            from check_results r
            where r.check_id = :checkId and r.checked_at between :from and :to
            group by bucket
            order by bucket
            """)
    List<LatencyBucket> latencyBuckets(@Param("checkId") Long checkId, @Param("from") Instant from,
                                       @Param("to") Instant to, @Param("bucketSeconds") long bucketSeconds);

    @Modifying
    @Query("delete from CheckResult r where r.checkedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);

    interface LatencyBucket {

        /** Number of whole buckets since the epoch. */
        Long getBucket();

        BigDecimal getAvgLatencyMs();

        Integer getMaxLatencyMs();

        Long getTotal();

        Long getDown();
    }

    interface StatusCount {

        CheckStatus getStatus();

        long getCount();
    }
}
