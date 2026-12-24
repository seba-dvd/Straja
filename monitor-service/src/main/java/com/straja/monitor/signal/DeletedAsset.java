package com.straja.monitor.signal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A deleted asset that incident-service does not know about yet. Written in the transaction that deletes the asset
 * and removed after a successful delivery, so its open incident is always closed (ADR 0003).
 */
@Entity
@Table(name = "deleted_assets")
public class DeletedAsset {

    @Id
    @Column(name = "asset_id")
    private Long assetId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "deleted_at", nullable = false)
    private Instant deletedAt;

    protected DeletedAsset() {
    }

    public DeletedAsset(Long assetId, String name, Instant deletedAt) {
        this.assetId = assetId;
        this.name = name;
        this.deletedAt = deletedAt;
    }

    public Long getAssetId() {
        return assetId;
    }

    public String getName() {
        return name;
    }
}
