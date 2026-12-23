from __future__ import annotations

import json
import os
import threading
import urllib.error
from collections.abc import Iterator
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from typing import Any

import pytest

import shipper


def line(eventid: str = "cowrie.login.failed", **fields: Any) -> str:
    base = {"eventid": eventid, "src_ip": "203.0.113.5", "timestamp": "2026-12-24T01:02:03.456789Z", "session": "abc"}
    return json.dumps(base | fields) + "\n"


def config(tmp_path: Path, url: str = "http://127.0.0.1:1") -> shipper.Config:
    return shipper.Config(tmp_path / "cowrie.json", tmp_path / "state.json", url, f"{url}/token", "honeypot-shipper", "s3cret")


class Inbox:
    def __init__(self) -> None:
        self.names: list[str] = []

    def __call__(self, events: list[dict[str, Any]]) -> None:
        self.names += [event["username"] for event in events]


def test_translates_the_events_straja_knows() -> None:
    login = shipper.translate(line(username="root", password="123").encode())
    assert login is not None
    assert (login["type"], login["srcIp"], login["username"], login["password"]) == ("LOGIN_FAILED", "203.0.113.5", "root", "123")
    assert login["occurredAt"] == "2026-12-24T01:02:03.456789Z"

    command = shipper.translate(line("cowrie.command.input", input="uname -a").encode())
    download = shipper.translate(line("cowrie.session.file_download", url="http://x/y").encode())
    assert command is not None and command["command"] == "uname -a"
    assert download is not None and download["command"] == "http://x/y"


@pytest.mark.parametrize("text", ["not json\n", "[]\n", line("cowrie.client.kex"), line(src_ip=None), "{}\n"])
def test_ignores_everything_else(text: str) -> None:
    assert shipper.translate(text.encode()) is None


def test_attacker_text_can_always_be_sent() -> None:
    event = shipper.translate(line(username="\ud800" + "x" * 9000).encode())
    assert event is not None
    json.dumps(event, ensure_ascii=False).encode("utf-8")
    assert len(event["username"]) == shipper.MAX_TEXT


def test_sends_only_complete_lines_and_remembers_the_position(tmp_path: Path) -> None:
    cfg, inbox = config(tmp_path), Inbox()
    half = line(username="two")
    cfg.log_file.write_text(line(username="one") + half[:20])
    assert shipper.ship_available(cfg, inbox) == 1

    with cfg.log_file.open("a") as file:
        file.write(half[20:])
    shipper.ship_available(cfg, inbox)
    shipper.ship_available(cfg, inbox)
    assert inbox.names == ["one", "two"]


def test_reads_the_rest_of_a_rotated_file_before_the_new_one(tmp_path: Path) -> None:
    cfg, inbox = config(tmp_path), Inbox()
    cfg.log_file.write_text(line(username="one"))
    shipper.ship_available(cfg, inbox)
    with cfg.log_file.open("a") as file:
        file.write(line(username="two"))
    os.rename(cfg.log_file, tmp_path / "cowrie.json.2026-12-24")
    cfg.log_file.write_text(line(username="three"))

    shipper.ship_available(cfg, inbox)
    assert inbox.names == ["one", "two", "three"]


def test_nothing_is_lost_when_straja_is_away(tmp_path: Path) -> None:
    cfg, inbox = config(tmp_path), Inbox()
    cfg.log_file.write_text(line(username="one"))

    def away(_: list[dict[str, Any]]) -> None:
        raise urllib.error.URLError("refused")

    with pytest.raises(urllib.error.URLError):
        shipper.ship_available(cfg, away)
    shipper.ship_available(cfg, inbox)
    assert inbox.names == ["one"]


def test_one_refused_event_does_not_block_the_others(tmp_path: Path) -> None:
    cfg, inbox = config(tmp_path), Inbox()
    cfg.log_file.write_text("".join(line(username=name) for name in ("one", "bad", "two", "three")))

    def picky(events: list[dict[str, Any]]) -> None:
        if any(event["username"] == "bad" for event in events):
            raise shipper.Rejected("HTTP 400")
        inbox(events)

    shipper.ship_available(cfg, picky)
    assert inbox.names == ["one", "two", "three"]


def test_large_logs_go_out_in_batches(tmp_path: Path) -> None:
    cfg = config(tmp_path)
    cfg.log_file.write_text("".join(line(username=f"u{i}") for i in range(450)))
    sizes: list[int] = []
    shipper.ship_available(cfg, lambda events: sizes.append(len(events)))
    assert sizes == [200, 200, 50]


def test_a_huge_line_is_skipped(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setattr(shipper, "MAX_LINE", 500)
    cfg, inbox = config(tmp_path), Inbox()
    cfg.log_file.write_text(line(username="x" * 2000) + line(username="ok"))
    shipper.ship_available(cfg, inbox)
    assert inbox.names == ["ok"]


def test_a_damaged_state_file_starts_from_the_beginning(tmp_path: Path) -> None:
    cfg, inbox = config(tmp_path), Inbox()
    cfg.state_file.write_text("{")
    cfg.log_file.write_text(line(username="one"))
    shipper.ship_available(cfg, inbox)
    assert inbox.names == ["one"]


def test_names_the_missing_setting() -> None:
    with pytest.raises(ValueError, match="COWRIE_LOG"):
        shipper.Config.from_env({})


@pytest.fixture
def server() -> Iterator[HTTPServer]:
    class Handler(BaseHTTPRequestHandler):
        def do_POST(self) -> None:
            body = self.rfile.read(int(self.headers["Content-Length"])).decode()
            self.server.seen.append((self.path, self.headers.get("Authorization"), body))  # type: ignore[attr-defined]
            status = self.server.statuses.pop(0) if self.server.statuses and self.path != "/token" else 200  # type: ignore[attr-defined]
            self.send_response(status)
            self.end_headers()
            self.wfile.write(json.dumps({"access_token": "t0ken", "expires_in": 300, "stored": 1}).encode())

        def log_message(self, *_: Any) -> None:
            pass

    http = HTTPServer(("127.0.0.1", 0), Handler)
    http.seen, http.statuses = [], []  # type: ignore[attr-defined]
    threading.Thread(target=http.serve_forever, daemon=True).start()
    yield http
    http.shutdown()
    http.server_close()


def test_one_token_serves_many_batches_and_a_401_gets_a_new_one(server: Any, tmp_path: Path) -> None:
    straja = shipper.Straja(config(tmp_path, f"http://127.0.0.1:{server.server_port}"))
    straja.send([{"key": "a"}])
    straja.send([{"key": "b"}])
    assert [path for path, _, _ in server.seen] == ["/token", "/api/ingest/events", "/api/ingest/events"]
    assert "client_secret=s3cret" in server.seen[0][2]
    assert server.seen[1][1] == "Bearer t0ken"

    server.statuses.append(401)
    with pytest.raises(urllib.error.HTTPError):
        straja.send([{"key": "c"}])
    straja.send([{"key": "c"}])
    assert [path for path, _, _ in server.seen][3:] == ["/api/ingest/events", "/token", "/api/ingest/events"]

    server.statuses.append(400)
    with pytest.raises(shipper.Rejected):
        straja.send([{"key": "d"}])
