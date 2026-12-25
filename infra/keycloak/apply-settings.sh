#!/bin/bash
# Runs at every start, once Keycloak is up (ADR 0013). Keycloak reads straja-realm.json only while its database is empty,
# so what may change later in .env is applied here: the public address and the secrets of the machine clients.
set -euo pipefail

kcadm() {
  /opt/keycloak/bin/kcadm.sh "$@" --config /tmp/kcadm.config
}

# Changes only the secret of a client. It goes in as JSON, so that a secret like 12e34 is not read as a number.
set_secret() {
  local secret=${2//\\/\\\\}
  kcadm update "clients/$1" -r straja --merge --file - <<< "{\"secret\": \"${secret//\"/\\\"}\"}"
}

# An account of its own, so people may change or replace kcadmin. kcadm takes the secret from KC_CLI_CLIENT_SECRET.
if ! answer=$(kcadm config credentials --server http://keycloak:8080 --realm master --client straja-setup 2>&1); then
  echo "${answer}"
  if [[ ${answer} == *"Invalid client"* ]]; then
    echo "KEYCLOAK_ADMIN_PASSWORD in .env must stay as it was at the first start. Put the old value back."
    echo "After restoring a backup it has to be the value from the day of that backup."
    echo "To change the password of kcadmin, use Keycloak's admin page instead."
  fi
  exit 1
fi

kcadm update realms/straja -s "attributes.frontendUrl=${STRAJA_URL}/auth"
set_secret monitor-service "${MONITOR_CLIENT_SECRET}"
set_secret incident-service "${INCIDENT_CLIENT_SECRET}"
set_secret honeypot-shipper "${HONEYPOT_CLIENT_SECRET}"
echo "Keycloak uses the settings from .env. People sign in at ${STRAJA_URL}"
