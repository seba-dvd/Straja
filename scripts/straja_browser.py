"""What the check scripts share: plain output, passwords from the settings file, and a small browser that signs in.

Standard library only. Passwords and tokens are never printed.
"""
import base64
import hashlib
import html
import http.cookiejar
import json
import os
import re
import secrets
import sys
import urllib.error
import urllib.parse
import urllib.request

CLIENT_ID = "straja-web"


def step(text):
    print(f"\n\033[1m== {text}\033[0m", flush=True)


def ok(text):
    print(f"   \033[32mOK\033[0m {text}", flush=True)


def fail(text):
    print(f"   \033[31mFAIL\033[0m {text}", flush=True)
    sys.exit(1)


def read_setting(name, path=".env", default=None):
    """The value of a setting. As with Docker Compose, the environment counts before the file."""
    if name in os.environ:
        return os.environ[name]
    try:
        with open(path, encoding="utf-8") as settings:
            for line in settings:
                if line.startswith(name + "="):
                    return line.split("=", 1)[1].strip()
    except FileNotFoundError:
        fail(f"{path} not found: run this from the repo root")
    if default is None:
        fail(f"{name} is missing in {path}")
    return default


def claims(token):
    payload = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))


class SecureCookiesOnThisComputer(http.cookiejar.DefaultCookiePolicy):
    """Like a browser: 'Secure' cookies may travel over plain HTTP on this computer, nowhere else."""

    def return_ok_secure(self, cookie, request):
        host = urllib.parse.urlparse(request.get_full_url()).hostname or ""
        here = host in ("localhost", "127.0.0.1", "::1") or host.endswith(".localhost")
        return here or super().return_ok_secure(cookie, request)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Browser:
    """Signs in with the authorization code flow and PKCE (S256), like the dashboard, Swagger UI and Postman."""

    def __init__(self, address, redirect_uri):
        self.issuer = address + "/auth/realms/straja"
        self.redirect_uri = redirect_uri
        self._oidc = self.issuer + "/protocol/openid-connect"
        cookies = urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar(policy=SecureCookiesOnThisComputer()))
        self._opener = urllib.request.build_opener(cookies, NoRedirect)

    def sign_in(self, username, password):
        """Fills in the sign-in form and returns the tokens."""
        verifier, state, url = self._authorization_request()
        status, _, page = self._open(url)
        form = re.search(r'action="([^"]+)"', page)
        if status != 200 or not form:
            fail(f"no sign-in form (HTTP {status})")
        fields = {"username": username, "password": password, "credentialId": ""}
        answer = self._open(html.unescape(form.group(1)), fields)
        if answer[0] == 200:
            fail(f"Keycloak did not let {username} in. Was the password changed in Straja? Then set the environment "
                 f"variable DEV_{username.upper()}_PASSWORD to the new one for this run.")
        return self._tokens_from(answer, state, verifier)

    def resume(self):
        """What a page reload does: new tokens from the running session without a form, or None when it has ended."""
        verifier, state, url = self._authorization_request(prompt="none")
        answer = self._open(url)
        if "error=login_required" in answer[1]:
            return None
        return self._tokens_from(answer, state, verifier)

    def renew(self, tokens):
        """New tokens for the refresh token, or None when Keycloak no longer accepts it."""
        status, _, body = self._open(self._oidc + "/token", {
            "grant_type": "refresh_token", "client_id": CLIENT_ID, "refresh_token": tokens["refresh_token"]})
        return json.loads(body) if status == 200 else None

    def sign_out(self, tokens):
        """Ends the session and returns the address Keycloak sends the browser to."""
        query = urllib.parse.urlencode({
            "id_token_hint": tokens["id_token"], "post_logout_redirect_uri": self.redirect_uri})
        status, location, _ = self._open(f"{self._oidc}/logout?{query}")
        return location if status in (302, 303) else f"(HTTP {status})"

    def _authorization_request(self, **extra):
        verifier = secrets.token_urlsafe(48)[:64]
        challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
        state = secrets.token_hex(16)
        query = urllib.parse.urlencode({
            "client_id": CLIENT_ID, "redirect_uri": self.redirect_uri, "response_type": "code", "scope": "openid",
            "state": state, "code_challenge": challenge, "code_challenge_method": "S256", **extra})
        return verifier, state, f"{self._oidc}/auth?{query}"

    def _tokens_from(self, answer, state, verifier):
        status, location, _ = answer
        if status not in (302, 303) or not location.startswith(self.redirect_uri):
            fail(f"signing in failed (HTTP {status}): Keycloak did not send the browser back")
        params = urllib.parse.parse_qs(urllib.parse.urlparse(location).query)
        if params.get("state") != [state] or "code" not in params:
            fail(f"signing in failed: {params.get('error', ['wrong state'])[0]}")
        status, _, body = self._open(self._oidc + "/token", {
            "grant_type": "authorization_code", "client_id": CLIENT_ID, "code": params["code"][0],
            "redirect_uri": self.redirect_uri, "code_verifier": verifier})
        if status != 200:
            fail(f"the token request failed (HTTP {status})")
        return json.loads(body)

    def _open(self, url, form=None):
        """Returns (status, Location header, body). Redirects are not followed."""
        data = urllib.parse.urlencode(form).encode() if form else None
        request = urllib.request.Request(url, data=data)
        if data:
            origin = urllib.parse.urlparse(self.redirect_uri)
            request.add_header("Origin", f"{origin.scheme}://{origin.netloc}")
        try:
            with self._opener.open(request, timeout=30) as response:
                return response.status, "", response.read().decode()
        except urllib.error.HTTPError as error:
            return error.code, error.headers.get("Location", ""), error.read().decode(errors="replace")
