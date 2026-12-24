package com.straja.monitor.signal;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DeletedAssetRepository extends JpaRepository<DeletedAsset, Long> {
}
