-- A lookup where no scoring provider answered has no score. That is "unknown", never 0 ("harmless").
ALTER TABLE threat_lookups
    MODIFY risk_score INT NULL,
    ADD COLUMN network_owner VARCHAR(255) NULL AFTER asn;

CREATE INDEX idx_threat_lookups_checked ON threat_lookups (checked_at);
