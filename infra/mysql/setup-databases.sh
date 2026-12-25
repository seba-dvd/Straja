#!/bin/bash
# Runs at every start, once MySQL is up (ADR 0013). One schema and one user per service, no cross-schema access.
# It creates what is missing and never touches existing data, so an older installation gets new schemas too.
# A database password changed in .env takes effect here.
set -euo pipefail

export MYSQL_PWD="${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}"

quote() {
  local text=${1//\\/\\\\}
  printf "'%s'" "${text//\'/\'\'}"
}

schema() {
  local user=$1 password
  password=$(quote "${2:?the password of $1 is required}")
  cat <<SQL
CREATE DATABASE IF NOT EXISTS ${user}_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${user}'@'%' IDENTIFIED BY ${password};
ALTER USER '${user}'@'%' IDENTIFIED BY ${password};
GRANT ALL PRIVILEGES ON ${user}_db.* TO '${user}'@'%';
SQL
}

{
  schema monitor "${MONITOR_DB_PASSWORD:-}"
  schema incident "${INCIDENT_DB_PASSWORD:-}"
  schema intel "${INTEL_DB_PASSWORD:-}"
  schema keycloak "${KEYCLOAK_DB_PASSWORD:-}"
} > /tmp/setup.sql
mysql --host=mysql --user=root < /tmp/setup.sql
echo "The databases are ready."
