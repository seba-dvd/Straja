#!/bin/bash
# Writes all databases of Straja into one file in /backups (ADR 0014).
#   backup.sh daily    one a day for as long as the container runs; removes the oldest daily ones
#   backup.sh LABEL    one now, for scripts/backup.py and scripts/restore.py; these are never removed automatically
set -uo pipefail
umask 077
export MYSQL_PWD="${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}"

cd /backups || exit 1
if [ ! -w . ]; then
  echo "User $(id -u):$(id -g) may not write to the backup folder. Change its owner, or set BACKUP_USER in .env." >&2
  exit 1
fi

# Prints the name of the new file. While it is being written it ends in .part, so every other file is complete.
backup() {
  local file
  file="straja-$(date -u +%Y%m%dT%H%M%SZ)-$1.sql.gz"
  if mysqldump --host=mysql --user=root --single-transaction --routines --events --hex-blob --set-gtid-purged=OFF \
      --add-drop-database --databases monitor_db incident_db intel_db keycloak_db | gzip > "$file.part" \
      && mv "$file.part" "$file"; then
    echo "$file"
  else
    rm -f "$file.part"
    return 1
  fi
}

if [ "${1:?daily or a label is required}" != daily ]; then
  backup "$1"
  exit
fi

if [[ ! ${BACKUP_KEEP:-} =~ ^[1-9][0-9]*$ ]]; then
  echo "BACKUP_KEEP in .env must be a whole number from 1." >&2
  exit 1
fi
while true; do
  # Left behind when the computer was switched off in the middle of a backup.
  find . -maxdepth 1 -name 'straja-*.sql.gz.part' -mmin +60 -delete
  # Not at a fixed time: a computer that is off at night still gets its backup.
  if [ -z "$(find . -maxdepth 1 -name 'straja-*-daily.sql.gz' -mmin -1440)" ]; then
    if backup daily; then
      ls -r straja-*-daily.sql.gz | tail -n +$((BACKUP_KEEP + 1)) | xargs -r rm -f
    else
      echo "The daily backup failed. The next try is in a minute." >&2
    fi
  fi
  sleep 60
done
