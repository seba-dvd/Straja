#!/usr/bin/env python3
"""Makes a backup of Straja now, in the same folder as the daily ones (ADR 0014). It is never removed automatically.

A backup holds all devices, incidents, users and machine secrets. Keep it as safe as .env.
Usage (repo root, Straja running):  python scripts/backup.py [--project NAME]
"""
import argparse
import json
import subprocess
from pathlib import Path

from straja_browser import fail, ok


def compose(project, *command):
    """Runs docker compose for a copy of Straja. It finds the containers by name, so it needs no files or settings."""
    return subprocess.run(["docker", "compose", "-p", project, *command],
                          capture_output=True, text=True, encoding="utf-8", errors="replace")


def backup_folder(project):
    """Where the backups are on this computer."""
    container = compose(project, "ps", "--all", "--quiet", "backup").stdout.strip()
    if not container:
        fail(f"no copy of Straja called '{project}' that makes backups. Start Straja first.")
    mounts = subprocess.run(["docker", "inspect", "--format", "{{json .Mounts}}", container],
                            capture_output=True, text=True, encoding="utf-8", check=True).stdout
    return Path(next(mount["Source"] for mount in json.loads(mounts) if mount["Destination"] == "/backups"))


def make_backup(project, label):
    """Returns (path of the new backup, None) or (None, reason)."""
    result = compose(project, "exec", "-T", "backup", "bash", "/backup.sh", label)
    if result.returncode:
        return None, (result.stderr or result.stdout).strip()
    return backup_folder(project) / result.stdout.strip(), None


def main():
    parser = argparse.ArgumentParser(description="Makes a backup of Straja now.")
    parser.add_argument("--project", default="straja", help="which copy of Straja (default: straja)")
    project = parser.parse_args().project
    backup_folder(project)
    path, reason = make_backup(project, "manual")
    if not path:
        fail(f"no backup was made: {reason}")
    ok(f"{path} ({path.stat().st_size / 1024:.0f} KB)")


if __name__ == "__main__":
    main()
