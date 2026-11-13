package com.straja.monitor.repository;

import java.time.Instant;
import java.util.List;

import com.straja.monitor.domain.Check;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckRepository extends JpaRepository<Check, Long> {

    Page<Check> findByAssetId(Long assetId, Pageable pageable);

    List<Check> findByAssetId(Long assetId);

    List<Check> findByEnabledTrueAndNextRunAtLessThanEqual(Instant now);
}
