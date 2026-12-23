package com.straja.incident.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentSource;
import com.straja.incident.domain.IncidentStatus;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    /**
     * The unresolved incident for a dedup key, if any (at most one exists), locked for update.
     * Looks up the unique {@code open_dedup_key} index, so only that one row is locked and
     * concurrent signals for the same problem are applied one after the other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.openDedupKey = :dedupKey")
    Optional<Incident> findOpenForUpdate(@Param("dedupKey") String dedupKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.id = :id")
    Optional<Incident> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select i from Incident i
            where i.type = com.straja.incident.domain.IncidentType.ATTACK
              and i.status <> com.straja.incident.domain.IncidentStatus.RESOLVED and i.lastSeenAt < :quietSince
            order by i.id
            """)
    List<Incident> findQuietAttacksForUpdate(@Param("quietSince") Instant quietSince);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select i from Incident i
            where i.source = :source and i.status <> com.straja.incident.domain.IncidentStatus.RESOLVED order by i.id
            """)
    List<Incident> findUnresolvedForUpdate(@Param("source") IncidentSource source);

    @Query("""
            select i from Incident i
            where (:status is null or i.status = :status)
              and (:severity is null or i.severity = :severity)
              and (:type is null or i.type = :type)
              and (:assetId is null or i.assetId = :assetId)
            """)
    Page<Incident> search(@Param("status") IncidentStatus status, @Param("severity") Severity severity,
                          @Param("type") IncidentType type,                          @Param("assetId") Long assetId, Pageable pageable);
}
