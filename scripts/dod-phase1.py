#!/usr/bin/env python3
"""Phase 1 Definition of Done, end to end, against the running Compose stack.

  1. Log in as analyst (authorization code + PKCE; there is no password grant) and add demo-nginx through the gateway.
  2. Stop demo-nginx: within about a minute there is exactly one open incident, with an alert.
  3. Start it again: the incident auto-resolves and the audit log shows the whole history.
  Plus negative security checks through the gateway.

Standard library only. Reads STRAJA_URL and DEV_ANALYST_PASSWORD from .env and never prints the password.
Usage (repo root, stack started):  python scripts/dod-phase1.py
"""
import json
import os
import subprocess
import time
import urllib.error
import urllib.request

from straja_browser import Browser, claims, fail, ok, read_setting, step

GATEWAY = os.environ.get("GATEWAY", "http://localhost:8080")
REDIRECT_URI = GATEWAY + "/swagger-ui/oauth2-redirect.html"
USERNAME = os.environ.get("DOD_USER", "analyst")
TIMEOUT_DOWN = int(os.environ.get("TIMEOUT_DOWN", "90"))
TIMEOUT_UP = int(os.environ.get("TIMEOUT_UP", "90"))


def call(method, path, token=None, body=None):
    """Returns (status, parsed JSON or None)."""
    request = urllib.request.Request(GATEWAY + path, method=method,
                                     data=json.dumps(body).encode() if body is not None else None)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(request) as response:
            raw = response.read()
            return response.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as error:
        raw = error.read()
        try:
            return error.code, json.loads(raw) if raw else None
        except ValueError:
            return error.code, None


def docker(*args):
    subprocess.run(["docker", *args], check=True, stdout=subprocess.DEVNULL)


def wait_for(predicate, timeout, interval=3):
    start = time.time()
    while time.time() - start < timeout:
        value = predicate()
        if value:
            return value, time.time() - start
        time.sleep(interval)
    return None, time.time() - start


def main():
    step(f"1. Log in as {USERNAME} (authorization code + PKCE)")
    address = read_setting("STRAJA_URL", default="http://localhost:5173")
    token = Browser(address, REDIRECT_URI).sign_in(USERNAME, read_setting("DEV_ANALYST_PASSWORD"))["access_token"]
    ok(f"access token, roles {claims(token)['realm_access']['roles']}")

    def api(method, path, body=None):
        status, payload = call(method, path, token, body)
        if status >= 300:
            fail(f"{method} {path} -> HTTP {status}: {payload}")
        return payload

    step("1. Add demo-nginx as an asset through the gateway")
    docker("start", "demo-nginx")
    name = "demo-nginx-" + time.strftime("%H%M%S")
    asset = api("POST", "/api/assets", {"name": name, "host": "demo-nginx", "type": "SERVER",
                                        "criticality": "HIGH", "location": "HOME"})
    check = api("POST", f"/api/assets/{asset['id']}/checks", {"type": "HTTP", "port": 8080, "path": "/",
                                                              "intervalSeconds": 10, "timeoutMs": 2000,
                                                              "failureThreshold": 3})
    ok(f"asset {asset['id']} ({name}), HTTP check {check['id']} every 10 s, DOWN after 3 failures")
    up, _ = wait_for(lambda: api("GET", f"/api/assets/{asset['id']}/status")["overall"] == "UP", 60, 2)
    if not up:
        fail("asset never became UP")
    ok("asset is UP")

    step("2. Stop demo-nginx")
    docker("stop", "demo-nginx")
    incident, took = wait_for(lambda: (api("GET", f"/api/incidents?status=OPEN&assetId={asset['id']}")
                                       ["content"] or [None])[0], TIMEOUT_DOWN)
    if not incident:
        fail(f"no incident after {TIMEOUT_DOWN} s")
    ok(f"incident {incident['id']} opened {took:.0f} s after the stop: [{incident['severity']}] {incident['title']}")
    time.sleep(20)
    open_count = api("GET", f"/api/incidents?status=OPEN&assetId={asset['id']}")["totalElements"]
    if open_count != 1:
        fail(f"expected exactly one open incident, found {open_count}")
    ok("still exactly one open incident (repeats are deduplicated)")
    alerts, _ = wait_for(lambda: api("GET", f"/api/incidents/{incident['id']}/alerts")["content"], 15, 1)
    if not alerts:
        fail("no alert recorded")
    detail = f" ({alerts[0]['detail']})" if alerts[0].get("detail") else ""
    ok(f"alert: {alerts[0]['channel']} {alerts[0]['status']}{detail}")

    step("3. Start demo-nginx again")
    docker("start", "demo-nginx")
    resolved, took = wait_for(lambda: api("GET", f"/api/incidents/{incident['id']}")["status"] == "RESOLVED",
                              TIMEOUT_UP)
    if not resolved:
        fail(f"incident not resolved after {TIMEOUT_UP} s")
    ok(f"incident {incident['id']} auto-resolved {took:.0f} s after the start")
    final = api("GET", f"/api/incidents/{incident['id']}")
    print(f"   occurrences: {final['occurrenceCount']}, opened {final['openedAt']}, resolved {final['resolvedAt']}")
    events = api("GET", f"/api/incidents/{incident['id']}/events?size=100")["content"]
    print("   audit log:")
    for event in events:
        comment = f"  - {event['comment']}" if event.get("comment") else ""
        print(f"     {event['createdAt']}  {event['action']:<13} by {event['actor']}{comment}")
    if events[0]["action"] != "OPENED" or events[-1]["action"] != "AUTO_RESOLVED":
        fail("audit log does not start with OPENED and end with AUTO_RESOLVED")
    time.sleep(2)
    print("   alerts:")
    for alert in api("GET", f"/api/incidents/{incident['id']}/alerts")["content"]:
        print(f"     {alert['trigger']:<9} {alert['channel']}  {alert['status']}")

    step("Security checks through the gateway")
    expectations = [
        ("no token", call("GET", "/api/assets")[0], 401),
        ("/internal/** (even with a valid token)", call("POST", "/internal/incidents/signals", token, {})[0], 404),
        ("analyst DELETE (ADMIN only)", call("DELETE", f"/api/assets/{asset['id']}", token)[0], 403),
        ("host outside the allowlist", call("POST", "/api/assets", token, {
            "name": "not-mine", "host": "8.8.8.8", "type": "SERVER", "criticality": "LOW",
            "location": "CLOUD"})[0], 422),
    ]
    for label, actual, expected in expectations:
        if actual != expected:
            fail(f"{label}: expected {expected}, got {actual}")
        ok(f"{label} -> {actual}")

    print("\n\033[32mPhase 1 Definition of Done: passed.\033[0m")


if __name__ == "__main__":
    main()
