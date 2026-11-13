#!/usr/bin/env python3
"""Phase 1 Definition of Done, end to end, against the running Compose stack.

  1. Log in as analyst (authorization code + PKCE; there is no password grant) and add demo-nginx through the gateway.
  2. Stop demo-nginx: within about a minute there is exactly one open incident, with an alert.
  3. Start it again: the incident auto-resolves and the audit log shows the whole history.
  Plus negative security checks through the gateway.

Standard library only. Reads DEV_ANALYST_PASSWORD from .env and never prints it.
Usage (repo root, stack started):  python scripts/dod-phase1.py
"""
import base64
import hashlib
import http.cookiejar
import html
import json
import os
import re
import secrets
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

GATEWAY = os.environ.get("GATEWAY", "http://localhost:8080")
KEYCLOAK = os.environ.get("KEYCLOAK", "http://localhost:8180")
OIDC = KEYCLOAK + "/realms/straja/protocol/openid-connect"
CLIENT_ID = "straja-web"
REDIRECT_URI = GATEWAY + "/swagger-ui/oauth2-redirect.html"
USERNAME = os.environ.get("DOD_USER", "analyst")
TIMEOUT_DOWN = int(os.environ.get("TIMEOUT_DOWN", "90"))
TIMEOUT_UP = int(os.environ.get("TIMEOUT_UP", "90"))


def step(text):
    print(f"\n\033[1m== {text}\033[0m", flush=True)


def ok(text):
    print(f"   \033[32mOK\033[0m {text}", flush=True)


def fail(text):
    print(f"   \033[31mFAIL\033[0m {text}", flush=True)
    sys.exit(1)


def read_env(name):
    try:
        with open(".env", encoding="utf-8") as env:
            for line in env:
                if line.startswith(name + "="):
                    return line.split("=", 1)[1].strip()
    except FileNotFoundError:
        fail("run from the repo root (.env not found)")
    fail(f"{name} missing in .env")


class LoopbackSecureCookiePolicy(http.cookiejar.DefaultCookiePolicy):
    """Like a browser: 'Secure' cookies may travel over plain HTTP to localhost (a secure context), nowhere else."""

    def return_ok_secure(self, cookie, request):
        host = urllib.parse.urlparse(request.get_full_url()).hostname
        return host in ("localhost", "127.0.0.1", "::1") or super().return_ok_secure(cookie, request)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def login():
    """Authorization code + PKCE (S256), exactly what Swagger UI and Postman do, driven over HTTP."""
    password = read_env("DEV_ANALYST_PASSWORD")
    verifier = secrets.token_urlsafe(48)[:64]
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    state = secrets.token_hex(16)
    jar = http.cookiejar.CookieJar(policy=LoopbackSecureCookiePolicy())
    browser = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    no_redirect = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar), NoRedirect)

    query = urllib.parse.urlencode({
        "client_id": CLIENT_ID, "redirect_uri": REDIRECT_URI, "response_type": "code", "scope": "openid",
        "state": state, "code_challenge": challenge, "code_challenge_method": "S256"})
    page = browser.open(f"{OIDC}/auth?{query}").read().decode()
    match = re.search(r'action="([^"]+)"', page)
    if not match:
        fail("Keycloak login form not found")
    action = html.unescape(match.group(1))
    form = urllib.parse.urlencode({"username": USERNAME, "password": password, "credentialId": ""}).encode()
    try:
        no_redirect.open(action, data=form)
        fail("login failed (Keycloak did not redirect back)")
    except urllib.error.HTTPError as redirect:
        if redirect.code not in (302, 303):
            fail(f"login failed (HTTP {redirect.code})")
        location = redirect.headers.get("Location", "")
    params = urllib.parse.parse_qs(urllib.parse.urlparse(location).query)
    if params.get("state", [""])[0] != state:
        fail("state mismatch")
    code = params.get("code", [""])[0]
    if not code:
        fail("login failed (no authorization code)")
    token_request = urllib.parse.urlencode({
        "grant_type": "authorization_code", "client_id": CLIENT_ID, "code": code,
        "redirect_uri": REDIRECT_URI, "code_verifier": verifier}).encode()
    tokens = json.load(urllib.request.urlopen(f"{OIDC}/token", data=token_request))
    return tokens["access_token"]


def claims(token):
    payload = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))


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
    token = login()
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
