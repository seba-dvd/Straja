# ADR 0006: One Swagger UI at the gateway

- **Status:** accepted
- **Date:** 2026-11-13

## Context
Services are not reachable from outside (only the gateway publishes a port), but each documents its API.

## Decision
- The gateway proxies each service's `/v3/api-docs` as `/v3/api-docs/{monitor|incident|intel}` and serves one Swagger
  UI at `/swagger-ui.html` with a service selector.
- Its "Authorize" button logs in at Keycloak (authorization code + PKCE, public client `straja-web`); requests then
  go through the gateway exactly like real clients.

## Consequences
- API docs are public (read-only). Acceptable for this project; can be restricted in Phase 5.
