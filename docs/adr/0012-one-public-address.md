# ADR 0012: One public address

- **Status:** accepted, extends ADR 0002
- **Date:** 2026-12-25

## Context
Straja opened only on the PC it runs on. The dashboard (5173) and Keycloak (8180) had two addresses, both `localhost` and
both fixed in several files. On a phone `localhost` is the phone itself, so signing in could not work.

## Decision
- One setting, `STRAJA_URL`, names the address people open. It defaults to `http://localhost:5173`.
- The dashboard's nginx serves everything under it: the dashboard at `/`, the gateway at `/api`, signing in at `/auth`.
- The issuer in every token is `STRAJA_URL/auth/realms/straja`. Keycloak gets it as the frontend URL of the realm
  `straja`, each service as `KEYCLOAK_ISSUER_URI`. Services still accept exactly one issuer and still fetch keys over the
  Docker network (ADR 0002).
- **nginx passes on only what signing in needs:** `/auth/resources/` and, for the realm `straja`, `.well-known`,
  `protocol/openid-connect` and `login-actions`. Everything else under `/auth` answers 404, above all the admin pages and
  the admin realm `master`. They stay on `http://localhost:8180`, reachable only on the computer itself.
- Keycloak trusts the `X-Forwarded-*` headers of a proxy, so nginx overwrites or removes each of them.
- **Signing in works at that address only.** The dashboard learns it from Keycloak. A page opened somewhere else, for
  example at `localhost`, goes there, and a setting that is not a usable address is explained on the sign-in page.
- HTTPS is ended by whatever stands in front, for example Tailscale at home (`docs/home-setup.md`). Browsers sign in only
  over HTTPS or on `localhost`.

## Alternatives
- **Two public addresses**, one for Keycloak: two certificates and two settings that must match.
- **Moving Keycloak itself to `/auth`** (`KC_HTTP_RELATIVE_PATH`): also moves the admin pages and the internal addresses,
  and gains nothing over a path in nginx.
- **Taking the address from each request:** more than one address would work at once, but then whoever sends a request
  chooses the issuer.

## Consequences
- `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` is gone: the services are told their internal addresses.
- Keycloak reads the address when it imports the realm, which happens each time its container is created. Once its data
  is kept (issue 9), the address must be updated at every start.
- `scripts/check-address.py` checks all of this against a running copy, at any address.
