# ADR 0004: Machine permissions as Keycloak client roles

- **Status:** accepted
- **Date:** 2026-11-13

## Context
Only monitor-service may call `POST /internal/incidents/signals`. Machine clients use client credentials.

## Decision
- Keycloak client `straja-api` represents the APIs; machine permissions are its **client roles**
  (`incident.signals`). The service account of client `monitor-service` holds that role.
- The shared converter maps `resource_access.straja-api.roles` to `PERM_<role>` authorities, realm roles to `ROLE_*`.
- incident-service requires `PERM_incident.signals` on `/internal/incidents/**` (URL rule and `@PreAuthorize`) and
  denies every other `/internal/**` path; the gateway never routes `/internal/**`.

## Alternatives
- A custom client scope (`scope` claim) was the first plan, but defining `clientScopes` in a realm import replaces
  Keycloak's default scopes (roles, profile, basic), which would break every other token.

## Consequences
- Human users never hold `PERM_*` authorities, not even ADMIN.
