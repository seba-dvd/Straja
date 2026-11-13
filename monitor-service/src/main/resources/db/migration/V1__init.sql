-- monitor_db initial schema. All timestamps are UTC, enums are stored as strings.

CREATE TABLE assets (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    name         VARCHAR(100) NOT NULL,
    host         VARCHAR(253) NOT NULL,
    type         VARCHAR(16)  NOT NULL,
    criticality  VARCHAR(16)  NOT NULL,
    location     VARCHAR(16)  NOT NULL,
    enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    CONSTRAINT pk_assets PRIMARY KEY (id),
    CONSTRAINT uk_assets_name UNIQUE (name)
);

CREATE TABLE checks (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    asset_id             BIGINT       NOT NULL,
    type                 VARCHAR(16)  NOT NULL,
    port                 INT          NULL,
    path                 VARCHAR(255) NULL,
    tls                  BOOLEAN      NOT NULL DEFAULT FALSE,
    interval_seconds     INT          NOT NULL,
    timeout_ms           INT          NOT NULL,
    failure_threshold    INT          NOT NULL,
    enabled              BOOLEAN      NOT NULL DEFAULT TRUE,
    -- runtime state (ADR 0003)
    current_status       VARCHAR(16)  NULL,
    consecutive_failures INT          NOT NULL DEFAULT 0,
    last_checked_at      DATETIME(6)  NULL,
    next_run_at          DATETIME(6)  NOT NULL,
    created_at           DATETIME(6)  NOT NULL,
    CONSTRAINT pk_checks PRIMARY KEY (id),
    CONSTRAINT fk_checks_asset FOREIGN KEY (asset_id) REFERENCES assets (id) ON DELETE CASCADE
);
CREATE INDEX idx_checks_due ON checks (enabled, next_run_at);

CREATE TABLE check_results (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    check_id   BIGINT       NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    latency_ms INT          NULL,
    message    VARCHAR(500) NULL,
    checked_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_check_results PRIMARY KEY (id),
    CONSTRAINT fk_results_check FOREIGN KEY (check_id) REFERENCES checks (id) ON DELETE CASCADE
);
CREATE INDEX idx_results_check_time ON check_results (check_id, checked_at);
CREATE INDEX idx_results_time ON check_results (checked_at);

-- Last asset-level status successfully delivered to incident-service (ADR 0003).
CREATE TABLE asset_signal_state (
    asset_id        BIGINT      NOT NULL,
    signaled_status VARCHAR(16) NOT NULL,
    signaled_at     DATETIME(6) NOT NULL,
    CONSTRAINT pk_asset_signal_state PRIMARY KEY (asset_id),
    CONSTRAINT fk_signal_asset FOREIGN KEY (asset_id) REFERENCES assets (id) ON DELETE CASCADE
);
