-- Attack events (honeypot, or a practice run), what is known about their source addresses, and incidents about them.

ALTER TABLE security_events
    -- Chosen by the sender, unique per source: sending a batch again stores nothing twice.
    ADD COLUMN event_key  VARCHAR(64) NOT NULL,
    ADD COLUMN session_id VARCHAR(64) NULL,
    ADD COLUMN sensor     VARCHAR(64) NULL,
    ADD CONSTRAINT uk_security_events_key UNIQUE (source, event_key),
    ADD INDEX idx_security_events_source_time (source, occurred_at),
    ADD INDEX idx_security_events_source_ip_time (source, src_ip, occurred_at),
    DROP INDEX idx_security_events_ip;

-- One row per attacking address. PENDING rows wait for a lookup at intel-service.
CREATE TABLE attacker_ips (
    source          VARCHAR(16)  NOT NULL,
    ip              VARCHAR(45)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    country_code    CHAR(2)      NULL,
    asn             VARCHAR(32)  NULL,
    network_owner   VARCHAR(255) NULL,
    risk_score      INT          NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)  NOT NULL,
    checked_at      DATETIME(6)  NULL,
    CONSTRAINT pk_attacker_ips PRIMARY KEY (source, ip)
);
CREATE INDEX idx_attacker_ips_due ON attacker_ips (status, next_attempt_at);

ALTER TABLE incidents
    ADD COLUMN src_ip  VARCHAR(45) NULL,
    ADD COLUMN rule_id VARCHAR(64) NULL;
CREATE INDEX idx_incidents_type_status_seen ON incidents (type, status, last_seen_at);
