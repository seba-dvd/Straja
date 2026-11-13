package com.straja.incident.repository;

import com.straja.incident.domain.IncidentEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentEventRepository extends JpaRepository<IncidentEvent, Long> {

    Page<IncidentEvent> findByIncidentId(Long incidentId, Pageable pageable);
}
