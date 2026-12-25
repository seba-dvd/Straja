#!/usr/bin/env python3
"""Replaces everything in Straja with a backup (ADR 0014).

  1. Check the file, say what it replaces, and ask.
  2. Save what is there now, so this can be undone.
  3. Stop the services, load the backup, start them again. If the backup cannot be loaded, what was there comes back.

After that people sign in with the passwords from the day of the backup. .env is not part of a backup: use the .env that
belongs to it. Restore only files you made yourself, because MySQL runs everything that is in them.

Usage (repo root, Straja running):
  python scripts/restore.py           the newest backup
  python scripts/restore.py FILE      this one: a path, or a name from the backup folder
"""
import argparse
import gzip
import re
import subprocess
import sys
import time
import zlib
from datetime import datetime, timezone
from pathlib import Path

from backup import backup_folder, compose, make_backup
from straja_browser import fail, ok, step

DATABASES = {"monitor_db", "incident_db", "intel_db", "keycloak_db"}
# Everything that uses the databases.
SERVICES = ["gateway", "backup", "monitor-service", "incident-service", "intel-service", "keycloak"]
BEFORE_RESTORE = "before-restore"

LOAD = 'set -o pipefail; gunzip | MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --user=root --binary-mode'
COUNT = """MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --user=root --skip-column-names --execute="SELECT
    (SELECT COUNT(*) FROM monitor_db.assets), (SELECT COUNT(*) FROM incident_db.incidents),
    (SELECT COUNT(*) FROM incident_db.incident_events)" """


def find(name, folder):
    if not name:
        backups = sorted(path for path in folder.glob("straja-*.sql.gz") if BEFORE_RESTORE not in path.name)
        return backups[-1] if backups else fail(f"there is no backup in {folder}")
    for path in (Path(name), folder / name):
        if path.is_file():
            return path
    fail(f"{name} was not found, also not in {folder}")


def read(path):
    """Reads the whole file and returns when it was made. Stops if it is damaged, unfinished or something else."""
    found, last = set(), b""
    try:
        with gzip.open(path) as lines:
            for line in lines:
                if line.startswith(b"-- Current Database: `"):
                    found.add(line.split(b"`")[1].decode())
                if line.strip():
                    last = line
    except (OSError, EOFError, zlib.error) as error:
        fail(f"{path} is damaged: {error}")
    finished = re.match(rb"-- Dump completed on (\S+ +\S+)", last)
    if not finished or found != DATABASES:
        fail(f"{path} is not a complete backup of Straja")
    made = datetime.strptime(finished[1].decode(), "%Y-%m-%d %H:%M:%S")
    return made.replace(tzinfo=timezone.utc).astimezone()


def confirmed():
    try:
        return input("Type yes to go on: ").strip().lower() == "yes"
    except EOFError:  # nobody is there to answer
        print()
        return False


def load(project, path):
    """Loads the file into MySQL. Returns None, or what went wrong."""
    with open(path, "rb") as file:
        result = subprocess.run(["docker", "compose", "-p", project, "exec", "-T", "mysql", "bash", "-c", LOAD],
                                stdin=file, capture_output=True, text=True, encoding="utf-8", errors="replace")
    return result.stderr.strip() or f"exit code {result.returncode}" if result.returncode else None


def start(project):
    """Starts everything that is stopped and waits until it works. Returns None, or what went wrong."""
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    started = compose(project, "start")
    if started.returncode:
        logs = compose(project, "logs", "--no-log-prefix", "--since", now, "setup-databases", "setup-keycloak").stdout
        reason = (started.stderr.strip() or f"exit code {started.returncode}").splitlines()[-1]
        return reason + "".join(f"\n   | {line}" for line in logs.splitlines())
    for _ in range(150):
        containers = subprocess.run(
            ["docker", "ps", "--filter", f"label=com.docker.compose.project={project}",
             "--format", '{{.Label "com.docker.compose.service"}} {{.Status}}'],
            capture_output=True, text=True, encoding="utf-8").stdout.splitlines()
        waiting = [line.split()[0] for line in containers
                   if "(health: starting)" in line or "(unhealthy)" in line or "Restarting" in line]
        if not waiting:
            return None
        time.sleep(2)
    return f"still not ready after five minutes: {', '.join(waiting)}"


def main():
    parser = argparse.ArgumentParser(description="Replaces everything in Straja with a backup.")
    parser.add_argument("file", nargs="?", help="a path, or a name from the backup folder (default: the newest)")
    parser.add_argument("--project", default="straja", help="which copy of Straja (default: straja)")
    parser.add_argument("--yes", action="store_true", help="do not ask")
    parser.add_argument("--skip-saving", action="store_true",
                        help="do not save what is there now, for example because it cannot be read any more")
    options = parser.parse_args()
    project = options.project

    step("1. The backup")
    path = find(options.file, backup_folder(project))
    ok(f"{path.name}, complete, made on {read(path):%d.%m.%Y at %H:%M}")
    print(f"\nThis replaces everything in '{project}': devices, incidents, the audit log, users and passwords.")
    if not options.yes and not confirmed():
        sys.exit("Nothing was changed.")

    undo = None
    if not options.skip_saving:
        step("2. Save what is there now")
        undo, reason = make_backup(project, BEFORE_RESTORE)
        if not undo:
            fail(f"that did not work, so nothing was changed: {reason}\n   To restore anyway, add --skip-saving")
        ok(undo.name)
    again = "python scripts/restore.py" + (f" --project {project}" if project != "straja" else "")
    way_back = f"\n   To go back to what was there: {again} --skip-saving {undo.name}" if undo else ""

    step("3. Restore")
    stopped = compose(project, "stop", *SERVICES)
    if stopped.returncode:
        fail(f"the services did not stop, so nothing was changed: {stopped.stderr.strip()}")
    reason = load(project, path)
    if reason:
        if undo and not load(project, undo) and not start(project):
            fail(f"the backup could not be loaded: {reason}\n   What was there before is back, and Straja is running.")
        fail(f"the backup was only partly loaded, and Straja stays switched off: {reason}{way_back}")
    ok("the data is back")
    print("   Starting Straja. This takes one or two minutes...", flush=True)
    reason = start(project)
    if reason:
        fail(f"but Straja did not start: {reason}{way_back}")
    devices, incidents, entries = compose(project, "exec", "-T", "mysql", "bash", "-c", COUNT).stdout.split()
    ok(f"Straja is running again. Devices: {devices}, incidents: {incidents}, audit entries: {entries}")
    print("\nSign in with the passwords from the day of the backup.")
    if undo:
        print(f"To undo this restore: {again} {undo.name}")


if __name__ == "__main__":
    main()
