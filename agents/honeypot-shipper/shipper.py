"""Sends what Cowrie (the honeypot) records to Straja.

Runs next to Cowrie on the isolated cloud VM. It follows ``cowrie.json``, translates the events Straja understands
and sends them in batches. Its Keycloak client can add events and read nothing, so an attacker who takes over the
VM learns nothing about the home network from it.

The position in the log is saved only after Straja confirmed a batch. After a crash or an outage a batch may be sent
twice; Straja recognises the event keys and stores nothing twice. Needs only the Python standard library.
"""

from __future__ import annotations

import hashlib
import json
import logging
import os
import signal
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from collections.abc import Callable, Iterator, Mapping
from dataclasses import dataclass
from pathlib import Path
from typing import Any

log = logging.getLogger("shipper")

BATCH_SIZE = 200
MAX_TEXT = 4000
# Far longer than any event Cowrie writes; a longer line is skipped instead of filling the memory.
MAX_LINE = 1_000_000
POLL_SECONDS = 5.0
MAX_BACKOFF_SECONDS = 300.0
TIMEOUT_SECONDS = 30

EVENT_TYPES = {
    "cowrie.session.connect": "CONNECTION",
    "cowrie.login.failed": "LOGIN_FAILED",
    "cowrie.login.success": "LOGIN_SUCCEEDED",
    "cowrie.command.input": "COMMAND",
    "cowrie.session.file_download": "FILE_DOWNLOAD",
    "cowrie.session.file_download.failed": "FILE_DOWNLOAD",
}


class Rejected(Exception):
    """Straja understood the batch and refuses it. Sending the same batch again cannot help."""


@dataclass(frozen=True)
class Config:
    log_file: Path
    state_file: Path
    straja_url: str
    token_url: str
    client_id: str
    client_secret: str

    @staticmethod
    def from_env(env: Mapping[str, str]) -> Config:
        def required(name: str) -> str:
            value = env.get(name, "").strip()
            if not value:
                raise ValueError(f"{name} is not set")
            return value

        return Config(
            log_file=Path(required("COWRIE_LOG")),
            state_file=Path(required("STATE_FILE")),
            straja_url=required("STRAJA_URL").rstrip("/"),
            token_url=required("TOKEN_URL"),
            client_id=env.get("CLIENT_ID", "").strip() or "honeypot-shipper",
            client_secret=required("CLIENT_SECRET"),
        )


@dataclass(frozen=True)
class Position:
    """Where to read on: the log file (its inode, because Cowrie starts a new file every day) and the offset in it."""

    inode: int
    offset: int


def translate(line: bytes) -> dict[str, Any] | None:
    """One line of ``cowrie.json`` as a Straja event, or None when Straja has no use for it."""
    try:
        raw = json.loads(line)
    except ValueError:
        return None
    if not isinstance(raw, dict):
        return None
    event_type = EVENT_TYPES.get(str(raw.get("eventid")))
    source_ip, timestamp = raw.get("src_ip"), raw.get("timestamp")
    if event_type is None or not isinstance(source_ip, str) or not isinstance(timestamp, str):
        return None
    event: dict[str, Any] = {
        # The same line always gets the same key, so Straja can tell a repeat from a new event.
        "key": hashlib.sha256(line.strip()).hexdigest(),
        "type": event_type,
        "srcIp": source_ip,
        "occurredAt": timestamp,
    }
    for name, value, limit in (
        ("username", raw.get("username"), MAX_TEXT),
        ("password", raw.get("password"), MAX_TEXT),
        ("command", raw.get("url") if event_type == "FILE_DOWNLOAD" else raw.get("input"), MAX_TEXT),
        ("sessionId", raw.get("session"), 64),
        ("sensor", raw.get("sensor"), 64),
    ):
        if value is not None:
            # Lone surrogates would make the request impossible to encode.
            event[name] = str(value).encode("utf-8", "replace").decode("utf-8")[:limit]
    return event


def read_batch(path: Path, offset: int) -> tuple[list[dict[str, Any]], int]:
    """Up to BATCH_SIZE events from ``offset`` on, and the offset after the last complete line that was read."""
    events: list[dict[str, Any]] = []
    with path.open("rb") as file:
        file.seek(offset)
        while len(events) < BATCH_SIZE:
            line = file.readline(MAX_LINE)
            if not line.endswith(b"\n"):
                if len(line) < MAX_LINE:
                    break  # Cowrie is still writing this line.
                while line and not line.endswith(b"\n"):
                    line = file.readline(MAX_LINE)
                if not line:
                    break
                offset = file.tell()
                log.warning("Skipped a line that is too long")
                continue
            offset = file.tell()
            event = translate(line)
            if event is not None:
                events.append(event)
    return events, offset


def load_position(path: Path) -> Position | None:
    try:
        raw = json.loads(path.read_text(encoding="utf-8"))
        return Position(int(raw["inode"]), int(raw["offset"]))
    except FileNotFoundError:
        return None
    except (ValueError, KeyError, TypeError):
        log.warning("The state file is damaged; reading the log from the start")
        return None


def save_position(path: Path, position: Position) -> None:
    """Replaces the file in one step, so a power cut leaves the old position or the new one, never half of it."""
    temporary = path.with_suffix(".tmp")
    with temporary.open("w", encoding="utf-8") as file:
        json.dump({"inode": position.inode, "offset": position.offset}, file)
        file.flush()
        os.fsync(file.fileno())
    os.replace(temporary, path)


def log_files(log_file: Path) -> list[Path]:
    """The rotated logs (``cowrie.json.2026-12-24``) from old to new, then the current one."""
    rotated = sorted(log_file.parent.glob(log_file.name + ".*"))
    return [*rotated, log_file] if log_file.exists() else rotated


def pending(log_file: Path, position: Position | None) -> Iterator[tuple[Path, Position]]:
    """The files that may hold unsent events and where to start in each, oldest first."""
    files = [(path, path.stat().st_ino) for path in log_files(log_file)]
    inodes = [inode for _, inode in files]
    start = inodes.index(position.inode) if position and position.inode in inodes else 0
    for path, inode in files[start:]:
        offset = position.offset if position and position.inode == inode else 0
        # A file that is shorter than the saved offset was emptied and started again.
        yield path, Position(inode, offset if offset <= path.stat().st_size else 0)


class Straja:
    """The two HTTP calls: get a token from Keycloak, send events."""

    def __init__(self, config: Config, clock: Callable[[], float] = time.monotonic) -> None:
        self._config = config
        self._clock = clock
        self._token = ""
        self._token_expires = 0.0

    def send(self, events: list[dict[str, Any]]) -> None:
        body = json.dumps({"events": events}).encode()
        try:
            self._post_events(body)
        except urllib.error.HTTPError as error:
            if error.code == 401:
                # The token was withdrawn, for example because Keycloak was set up again. Get a new one next time.
                self._token = ""
            elif error.code in (400, 413, 422):
                raise Rejected(f"HTTP {error.code}") from error
            raise

    def _post_events(self, body: bytes) -> None:
        _post(
            f"{self._config.straja_url}/api/ingest/events",
            body,
            {"Content-Type": "application/json", "Authorization": f"Bearer {self._access_token()}"},
        )

    def _access_token(self) -> str:
        if not self._token or self._clock() >= self._token_expires:
            form = {
                "grant_type": "client_credentials",
                "client_id": self._config.client_id,
                "client_secret": self._config.client_secret,
            }
            answer = _post(
                self._config.token_url,
                urllib.parse.urlencode(form).encode(),
                {"Content-Type": "application/x-www-form-urlencoded"},
            )
            self._token = str(answer["access_token"])
            self._token_expires = self._clock() + max(0.0, float(answer.get("expires_in", 60)) - 30)
        return self._token


def _post(url: str, body: bytes, headers: dict[str, str]) -> dict[str, Any]:
    request = urllib.request.Request(url, data=body, headers=headers, method="POST")
    with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as response:
        answer = json.load(response)
    if not isinstance(answer, dict):
        raise ValueError("unexpected answer")
    return answer


def deliver(send: Callable[[list[dict[str, Any]]], None], events: list[dict[str, Any]]) -> None:
    """Sends the events. When Straja refuses the batch, halves it until only the refused event is left out."""
    try:
        send(events)
    except Rejected as error:
        if len(events) == 1:
            log.warning("Straja refused an event (%s); skipping it", error)
            return
        middle = len(events) // 2
        deliver(send, events[:middle])
        deliver(send, events[middle:])


def ship_available(config: Config, send: Callable[[list[dict[str, Any]]], None]) -> int:
    """Sends everything that is in the logs now. Raises when Straja cannot be reached; nothing is lost then."""
    sent = 0
    for path, start in pending(config.log_file, load_position(config.state_file)):
        offset = start.offset
        while True:
            events, after = read_batch(path, offset)
            if events:
                deliver(send, events)
                sent += len(events)
            if after == offset:
                break
            offset = after
            save_position(config.state_file, Position(start.inode, offset))
    return sent


def run(config: Config, stop: threading.Event) -> None:
    straja = Straja(config)
    wait = POLL_SECONDS
    while not stop.is_set():
        try:
            sent = ship_available(config, straja.send)
            if sent:
                log.info("Sent %d events", sent)
            wait = POLL_SECONDS
        except (OSError, ValueError, KeyError) as error:
            # URLError, HTTPError and timeouts are OSErrors. Only the kind is logged: details may hold a secret.
            wait = min(wait * 2, MAX_BACKOFF_SECONDS)
            code = f" {error.code}" if isinstance(error, urllib.error.HTTPError) else ""
            log.warning("Not sent (%s%s); trying again in %.0f s", type(error).__name__, code, wait)
        stop.wait(wait)


def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    try:
        config = Config.from_env(os.environ)
    except ValueError as error:
        log.error("%s", error)
        return 2
    stop = threading.Event()
    for name in (signal.SIGTERM, signal.SIGINT):
        signal.signal(name, lambda *_: stop.set())
    log.info("Following %s", config.log_file)
    run(config, stop)
    return 0


if __name__ == "__main__":
    sys.exit(main())
