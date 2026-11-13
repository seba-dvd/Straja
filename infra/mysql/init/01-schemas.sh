#!/bin/bash
# Runs once, on first start of an empty MySQL data volume (docker-entrypoint-initdb.d).
# One schema and one least-privilege user per service; no cross-schema access.
set -euo pipefail

: "${MONITOR_DB_PASSWORD:?MONITOR_DB_PASSWORD is required}"
: "${INCIDENT_DB_PASSWORD:?INCIDENT_DB_PASSWORD is required}"
: "${INTEL_DB_PASSWORD:?INTEL_DB_PASSWORD is required}"

mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS monitor_db  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS incident_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS intel_db    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'monitor'@'%'  IDENTIFIED BY '${MONITOR_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'incident'@'%' IDENTIFIED BY '${INCIDENT_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'intel'@'%'    IDENTIFIED BY '${INTEL_DB_PASSWORD}';

GRANT ALL PRIVILEGES ON monitor_db.*  TO 'monitor'@'%';
GRANT ALL PRIVILEGES ON incident_db.* TO 'incident'@'%';
GRANT ALL PRIVILEGES ON intel_db.*    TO 'intel'@'%';
FLUSH PRIVILEGES;
SQL
