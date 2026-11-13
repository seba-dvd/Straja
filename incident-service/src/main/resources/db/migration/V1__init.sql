-- incident_db initial schema. All timestamps are UTC, enums are stored as strings.

CREATE TABLE incidents (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    asset_id         BIGINT       NULL,
    asset_name       VARCHAR(100) NULL,
    source           VARCHAR(16)  NOT NULL,
    type             VARCHAR(32)  NOT NULL,
    severity         VARCHAR(16)  NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    title            VARCHAR(200) NOT NULL,
    dedup_key        VARCHAR(128) NOT NULL,
    -- Equals dedup_key while the incident is not resolved, NULL afterwards. The unique key on it makes
    -- "one open incident per dedup key" a database guarantee, also under concurrent signals (ADR 0005).
    open_dedup_key   VARCHAR(128) GENERATED ALWAYS AS (CASE WHEN status <> 'RESOLVED' THEN dedup_key END) STORED,
    mitre_technique  VARCHAR(16)  NULL,
    occurrence_count INT          NOT NULL DEFAULT 1,
    opened_at        DATETIME(6)  NOT NULL,
    last_seen_at     DATETIME(6)  NOT NULL,
    acked_at         DATETIME(6)  NULL,
    resolved_at      DATETIME(6)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_incidents PRIMARY KEY (id),
    CONSTRAINT uk_incidents_open_dedup UNIQUE (open_dedup_key)
);
CREATE INDEX idx_incidents_status_opened ON incidents (status, opened_at);
CREATE INDEX idx_incidents_asset ON incidents (asset_id);

-- Audit log: every state change of an incident (who, what, when). Append-only.
CREATE TABLE incident_events (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    incident_id BIGINT        NOT NULL,
    actor       VARCHAR(100)  NOT NULL,
    action      VARCHAR(32)   NOT NULL,
    comment     VARCHAR(1000) NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT pk_incident_events PRIMARY KEY (id),
    CONSTRAINT fk_events_incident FOREIGN KEY (incident_id) REFERENCES incidents (id)
);
CREATE INDEX idx_events_incident ON incident_events (incident_id, id);

CREATE TABLE alerts (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    incident_id BIGINT       NOT NULL,
    channel     VARCHAR(16)  NOT NULL,
    trigger_event VARCHAR(16) NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    detail      VARCHAR(500) NULL,
    created_at  DATETIME(6)  NOT NULL,
    sent_at     DATETIME(6)  NULL,
    CONSTRAINT pk_alerts PRIMARY KEY (id),
    CONSTRAINT fk_alerts_incident FOREIGN KEY (incident_id) REFERENCES incidents (id)
);
CREATE INDEX idx_alerts_incident ON alerts (incident_id, id);

-- Raw security events (honeypot, probe). Created now so the schema is stable; filled from Phase 2 on.
-- TODO(phase2): ingestion, enrichment and stats.
CREATE TABLE security_events (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    source      VARCHAR(16)  NOT NULL,
    event_type  VARCHAR(64)  NOT NULL,
    src_ip      VARCHAR(45)  NULL,
    username    VARCHAR(255) NULL,
    password    VARCHAR(255) NULL,
    command     TEXT         NULL,
    asset_id    BIGINT       NULL,
    raw_json    JSON         NULL,
    occurred_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_security_events PRIMARY KEY (id)
);
CREATE INDEX idx_security_events_time ON security_events (occurred_at);
CREATE INDEX idx_security_events_ip ON security_events (src_ip);

-- TODO(phase3): response_actions
