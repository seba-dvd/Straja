-- intel_db initial schema. Created now so the schema is stable; filled from Phase 2 on.
-- TODO(phase2): threat lookups and cache bookkeeping. TODO(phase4): cve_matches.

CREATE TABLE threat_lookups (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    indicator      VARCHAR(255) NOT NULL,
    indicator_type VARCHAR(16)  NOT NULL,
    risk_score     INT          NOT NULL,
    country        VARCHAR(2)   NULL,
    asn            VARCHAR(64)  NULL,
    sources_json   JSON         NULL,
    checked_at     DATETIME(6)  NOT NULL,
    expires_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_threat_lookups PRIMARY KEY (id),
    CONSTRAINT uk_threat_lookups_indicator UNIQUE (indicator_type, indicator)
);
CREATE INDEX idx_threat_lookups_expires ON threat_lookups (expires_at);
