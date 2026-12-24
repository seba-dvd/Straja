# ADR 0002: Keycloak issuer vs. internal URL

- **Status:** accepted; the public address changed in [ADR 0012](0012-one-public-address.md)
- **Date:** 2026-11-13

## Context
Browsers and Postman reach Keycloak at `http://localhost:8180`; services reach it at `http://keycloak:8080` on the
Docker network. Tokens must carry one stable issuer that every service can validate.

## Decision
- Keycloak runs with `KC_HOSTNAME=http://localhost:8180` and `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`: the `iss` claim
  is always the public URL, while token and JWKS endpoints are also served on the internal hostname.
- Every service (and the gateway) validates `iss = http://localhost:8180/realms/straja`, `aud` contains `straja-api`,
  expiry and signature, and fetches keys from the internal JWKS URL (`straja.security.*`, shared code in `common`).

## Consequences
- No dependency on Keycloak's discovery document at startup.
- When deployed behind Caddy (Phase 5) only `KC_HOSTNAME` and `KEYCLOAK_ISSUER_URI` change.
