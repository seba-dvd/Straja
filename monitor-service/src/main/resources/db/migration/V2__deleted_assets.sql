-- Deleted assets that incident-service has not been told about yet (ADR 0003). No foreign key: the asset is gone.
CREATE TABLE deleted_assets (
    asset_id   BIGINT       NOT NULL,
    name       VARCHAR(100) NOT NULL,
    deleted_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_deleted_assets PRIMARY KEY (asset_id)
);
