package com.straja.incident.repository;

import java.util.Optional;

import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentStatus;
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

    @Query("""
            select i from Incident i
            where (:status is null or i.status = :status)
              and (:severity is null or i.severity = :severity)
              and (:assetId is null or i.assetId = :assetId)
            """)
    Page<Incident> search(@Param("status") IncidentStatus status, @Param("severity") Severity severity,
                          @Param("assetId") Long assetId, Pageable pageable);
}
