package com.straja.monitor.signal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetSignalStateRepository extends JpaRepository<AssetSignalState, Long> {

    List<AssetSignalState> findBySignaledStatus(AssetSignalState.Status status);
}
