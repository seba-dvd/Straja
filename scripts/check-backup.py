#!/usr/bin/env python3
"""Checks that a backup brings everything back: restores one into a second, empty copy of Straja (ADR 0014).

  1. Read the running copy: devices, checks, incidents and the audit log.
  2. Make a backup with scripts/backup.py.
  3. Start an empty copy next to it and restore the backup there with scripts/restore.py.
  4. The second copy shows the same, and has the same users.
  5. No password or key from the settings appears in the output, the logs or the file names.

This takes about six minutes. The running copy only gets one more backup file, and the second one is removed again.
Usage (repo root, Straja running):  python scripts/check-backup.py [--project NAME] [--env-file FILE]
"""
import argparse
import http.client
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
from pathlib import Path

from backup import backup_folder, compose
from straja_browser import Browser, claims, fail, ok, read_setting, step

SECOND = "straja-restored"
SECOND_ADDRESS = "http://localhost:5273"
SCRIPTS = Path(__file__).parent
# A running copy changes these by itself, except in a resolved incident.
LIVE = {"currentStatus", "consecutiveFailures", "lastCheckedAt", "nextRunAt",
        "status", "occurrenceCount", "lastSeenAt", "ackedAt", "resolvedAt"}


class Reader:
    """Reads a copy of Straja through its public address, like the dashboard does."""

    def __init__(self, address, password):
        self.token = Browser(address, redirect_uri=address + "/").sign_in("viewer", password)["access_token"]
        self.person = claims(self.token)["sub"]
        # One connection for everything: on Windows each new one to localhost takes two seconds.
        url = urllib.parse.urlsplit(address)
        connect = http.client.HTTPSConnection if url.scheme == "https" else http.client.HTTPConnection
        self.connection = connect(url.netloc, timeout=30)

    def get(self, path):
        while True:
            self.connection.request("GET", path, headers={"Authorization": "Bearer " + self.token})
            response = self.connection.getresponse()
            body = response.read()
            if response.status == 200:
                return json.loads(body)
            if response.status != 429:
                fail(f"{path} answers HTTP {response.status}")
            time.sleep(1)  # the rate limit of the gateway

    def list(self, path):
        items, page, pages = [], 0, 1
        while page < pages:
            answer = self.get(f"{path}?sort=id&size=100&page={page}")
            items, page, pages = items + answer["content"], page + 1, answer["totalPages"]
        return items

    def everything(self):
        devices, incidents = self.list("/api/assets"), self.list("/api/incidents")
        return {
            "devices": devices,
            "checks": [check for device in devices for check in self.list(f"/api/assets/{device['id']}/checks")],
            "incidents": incidents,
            "audit entries": [entry for incident in incidents
                              for entry in self.list(f"/api/incidents/{incident['id']}/events")],
        }


def different(before, after):
    """The numbers of the items that are missing or not the same."""
    found = {item["id"]: item for item in after}
    return [item["id"] for item in before
            if any(found.get(item["id"], {}).get(key) != value for key, value in item.items()
                   if key not in LIVE or item.get("status") == "RESOLVED")]


def run(script, *arguments):
    """Runs one of the scripts, shows what it says, and returns it."""
    result = subprocess.run([sys.executable, str(SCRIPTS / script), *arguments],
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8")
    print("".join(f"   | {line}\n" for line in result.stdout.splitlines() if line.strip()), end="", flush=True)
    if result.returncode:
        fail(f"{script} ended with exit code {result.returncode}")
    return result.stdout


def leaked(text, settings):
    """The names of the settings whose secret value appears in the text."""
    found = []
    for line in Path(settings).read_text(encoding="utf-8").splitlines():
        name, _, value = line.partition("=")
        value = value.strip().strip("'\"")
        if re.search("PASSWORD|SECRET|TOKEN|KEY", name) and len(value) >= 8 and value in text:
            found.append(name)
    return found


def main():
    parser = argparse.ArgumentParser(description="Restores a backup into a second, empty copy of Straja.")
    parser.add_argument("--project", default="straja", help="the running copy (default: straja)")
    parser.add_argument("--env-file", default=".env", help="its settings file (default: .env)")
    options = parser.parse_args()
    password = read_setting("DEV_VIEWER_PASSWORD", options.env_file)
    address = read_setting("STRAJA_URL", options.env_file, default="http://localhost:5173")
    compose(SECOND, "down")  # what a failed run left behind

    step(f"1. Read {address}")
    first = Reader(address, password)
    before = first.everything()
    if not all(before.values()):
        fail("it needs at least one device and one incident. scripts/dod-phase1.py makes both")
    ok(", ".join(f"{len(items)} {kind}" for kind, items in before.items()))

    step("2. Make a backup")
    output = run("backup.py", "--project", options.project)
    backup = max(backup_folder(options.project).glob("straja-*-manual.sql.gz"))

    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        try:
            step(f"3. Start an empty copy at {SECOND_ADDRESS} and restore the backup there")
            started = subprocess.run(
                ["docker", "compose", "-p", SECOND, "-f", "infra/docker-compose.yml",
                 "-f", "infra/docker-compose.second.yml", "--env-file", options.env_file, "up", "--detach", "--wait"],
                env={**os.environ, "STRAJA_URL": SECOND_ADDRESS, "BACKUP_DIR": folder},
                capture_output=True, text=True, encoding="utf-8", errors="replace")
            if started.returncode:
                fail(f"the second copy did not start: {started.stderr[-1000:]}")
            empty = Reader(SECOND_ADDRESS, password)
            if any(empty.everything().values()):
                fail("the second copy is not empty")
            ok("it is empty")
            output += run("restore.py", "--project", SECOND, "--yes", str(backup))

            step("4. Compare")
            second = Reader(SECOND_ADDRESS, password)
            after = second.everything()
            for kind, items in before.items():
                wrong = different(items, after[kind])
                if wrong:
                    fail(f"{len(wrong)} of {len(items)} {kind} are missing or different: {wrong[:10]}")
                ok(f"{len(items)} {kind} are the same")
            if second.person == empty.person or second.person != first.person:
                fail("the users do not come from the backup")
            ok("the users come from the backup, not from a new installation")

            step("5. Look for passwords")
            for project in (options.project, SECOND):
                output += compose(project, "logs", "backup").stdout
                output += "\n".join(path.name for path in backup_folder(project).iterdir())
            names = leaked(output, options.env_file)
            if names:
                fail(f"the value of {', '.join(names)} appears in the output, the logs or a file name")
            ok("none in the output, the logs or the file names")
        except BaseException:
            compose(SECOND, "stop")  # its logs may say why
            raise
        compose(SECOND, "down")

    print("\n\033[32mA backup brings everything back.\033[0m")


if __name__ == "__main__":
    main()
