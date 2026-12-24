#!/usr/bin/env python3
"""Checks that Straja works at its public address (STRAJA_URL, ADR 0012), against the running Compose stack.

  1. Keycloak names that address and no other.
  2. Sign in like the dashboard does, and call every service with the token.
  3. Stay signed in: renew the token, and resume the session like a page reload.
  4. Sign out: the session and its tokens stop working.
  5. The admin pages of Keycloak cannot be reached there.

Standard library only. Reads STRAJA_URL and DEV_VIEWER_PASSWORD from .env and never prints the password.
Usage (repo root, stack started):  python scripts/check-address.py [--env-file FILE]
"""
import argparse
import json
import urllib.error
import urllib.request

from straja_browser import Browser, NoRedirect, claims, fail, ok, read_setting, step

OPENER = urllib.request.build_opener(NoRedirect)

# None of these may reach Keycloak, however the path is written.
BLOCKED = [
    "/auth/",
    "/auth/admin/",
    "/auth/admin/master/console/",
    "/auth/admin/realms/straja/users",
    "/auth/realms/master/protocol/openid-connect/auth",
    "/auth/realms/master/.well-known/openid-configuration",
    "/auth/realms/straja/../master/.well-known/openid-configuration",
    "/auth/realms/straja/protocol/openid-connect/..%2f..%2f..%2fmaster/.well-known/openid-configuration",
    "/auth/realms/straja/protocol/openid-connect/%2e%2e/%2e%2e/%2e%2e/%2e%2e/admin/",
    "/auth/realms/straja/protocol/openid-connect/..;/..;/..;/..;/admin/",
    "/auth/resources/..%2fadmin/",
    "/auth//admin/",
    "/auth/realms/straja/clients-registrations/default",
    "/auth/metrics",
    "/auth/health",
]


def get(url, token=None):
    """Returns (status, body)."""
    request = urllib.request.Request(url)
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        with OPENER.open(request, timeout=30) as response:
            return response.status, response.read().decode(errors="replace")
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode(errors="replace")


def expect(condition, good, bad):
    if not condition:
        fail(bad)
    ok(good)


def main():
    parser = argparse.ArgumentParser(description="Checks that Straja works at its public address.")
    parser.add_argument("--env-file", default=".env", help="settings file (default: .env)")
    settings = parser.parse_args().env_file
    address = read_setting("STRAJA_URL", settings, default="http://localhost:5173")
    password = read_setting("DEV_VIEWER_PASSWORD", settings)
    browser = Browser(address, redirect_uri=address + "/")

    step(f"1. Keycloak names {address}")
    status, body = get(browser.issuer + "/.well-known/openid-configuration")
    expect(status == 200, "the sign-in service answers", f"{browser.issuer} answers HTTP {status}")
    names = {key: value for key, value in json.loads(body).items()
             if key in ("issuer", "authorization_endpoint", "token_endpoint", "jwks_uri", "end_session_endpoint")}
    wrong = {key: value for key, value in names.items() if not value.startswith(browser.issuer)}
    expect(len(names) == 5 and not wrong, "all its addresses start with it", f"wrong addresses: {wrong or names}")

    def services_accept(token, when):
        for service, path in (("monitor", "/api/assets/status"), ("incident", "/api/incidents?size=1"),
                              ("intel", "/api/intel/status")):
            answer, _ = get(address + path, token)
            if answer != 200:
                fail(f"{when}: {service}-service answers HTTP {answer} to {path}")
        ok(f"{when}: monitor-, incident- and intel-service accept the token")

    step("2. Sign in")
    tokens = browser.sign_in("viewer", password)
    issuer = claims(tokens["access_token"])["iss"]
    expect(issuer == browser.issuer, f"token issued by {issuer}", f"wrong issuer in the token: {issuer}")
    services_accept(tokens["access_token"], "after signing in")
    status, _ = get(address + "/api/assets/status")
    expect(status == 401, "without a token the API answers 401", f"without a token the API answers {status}")

    step("3. Stay signed in")
    renewed = browser.renew(tokens)
    expect(renewed and renewed["access_token"] != tokens["access_token"], "the token was renewed", "no renewal")
    services_accept(renewed["access_token"], "after the renewal")
    resumed = browser.resume()
    expect(resumed, "a page reload resumes the session without a password", "a page reload asks for the password")
    services_accept(resumed["access_token"], "after the reload")

    step("4. Sign out")
    target = browser.sign_out(resumed)
    expect(target == address + "/", f"Keycloak sends the browser back to {target}", f"sign-out ends at {target}")
    expect(browser.resume() is None, "a page reload shows the sign-in page", "the session is still open")
    expect(browser.renew(renewed) is None, "the old token cannot be renewed", "the old token still works")

    step("5. Keycloak's admin pages")
    reachable = [f"{path} ({status})" for path in BLOCKED for status, _ in [get(address + path)]
                 if status not in (400, 404)]
    expect(not reachable, f"{len(BLOCKED)} blocked paths answer 'not found'", f"reachable: {', '.join(reachable)}")

    print(f"\n\033[32mStraja works at {address}\033[0m")


if __name__ == "__main__":
    main()
