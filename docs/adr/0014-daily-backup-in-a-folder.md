# ADR 0014: A daily backup in a folder on the computer

- **Status:** accepted
- **Date:** 2026-12-25

## Context
Everything Straja knows is in one MySQL volume. A broken disk, a mistake or a failed update would lose all of it. Straja will
also move from a PC to a server one day.

## Decision
- The container `backup` writes one file a day with all four databases to the folder `backups/` and keeps the newest 14. It
  looks every minute whether the newest file is older than 24 hours, instead of waiting for a fixed hour, so a computer that
  is off at night gets its backup too.
- One `mysqldump` in one transaction: devices, incidents and users in a file belong to the same moment, and nothing has to
  stop for it. A file gets its final name only when it is complete.
- `scripts/backup.py` makes one by hand. Only daily ones are ever removed automatically.
- `scripts/restore.py` reads the whole file first, asks, saves what is there now, stops the services, loads the file and
  starts everything again. It replaces whole databases, so nothing newer stays behind. Flyway and Keycloak then update old
  data as after any other update. If the file cannot be loaded, what was there before comes back.
- `scripts/check-backup.py` restores a backup into a second, empty copy and compares both through the API. The data of that
  copy is only in memory, so nothing is left of it. CI does this for every pull request.

## Alternatives
- **Copying the volume:** MySQL has to stop for it, and the copy fits only the same version of MySQL.
- **A scheduled task of Windows, or cron:** one more thing to set up by hand on every computer.
- **A Docker volume for the backups:** nobody sees it, and it is lost together with Docker.
- **A MySQL user with fewer rights:** it needs a new secret in the `.env` of every installation. The container reads all the
  data anyway, has no port and runs only this script, so it uses the administrator of MySQL.
- **Encrypted files:** the key gets lost just when it is needed. An encrypted disk does the same without that risk.

## Consequences
- A backup holds password hashes, the keys that sign the tokens, and the machine secrets. It is as private as `.env`. Git and
  the image builds ignore the folder.
- `.env` is not in a backup and has to be kept as well. With another `KEYCLOAK_ADMIN_PASSWORD` than on the day of the backup
  Straja does not start, and says so.
- The folder is on the same disk as Straja unless `BACKUP_DIR` names another one. The guide asks to keep a copy elsewhere.
- A backup needs the same or a newer version of Straja, never an older one.
- When backups fail the container turns unhealthy, and `start-straja.cmd` shows the reason. Nobody gets a message yet.
- A restore takes one or two minutes, and nothing is watched in that time.
