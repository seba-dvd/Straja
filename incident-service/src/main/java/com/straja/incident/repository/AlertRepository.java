package com.straja.incident.repository;

import com.straja.incident.domain.Alert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    Page<Alert> findByIncidentId(Long incidentId, Pageable pageable);
}
