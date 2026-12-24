# ADR 0007: Dashboard before Phase 2, Suricata in Phase 3

- **Status:** accepted
- **Date:** 2026-12-23

## Context
Phase 1 works end to end but can only be used through Swagger or Postman. The roadmap put the dashboard in Phase 4,
and phases are not supposed to overlap. Phase 1 also still lacks the real Telegram message (it needs a bot token).
Straja should combine proven security tools instead of re-implementing them.

## Decision
- Build the dashboard **now**, limited to what the Phase 1 API already offers: status, checks, latency, uptime and
  incident triage. Each later phase adds its own screens. This is a one-time exception to the phase order.
- **Same origin.** The browser talks only to the dashboard's nginx (port 5173), which proxies `/api/**` to the
  gateway. The gateway needs no CORS configuration and `/internal/**` is not proxied.
- **Tokens stay in memory.** Login is authorization code + PKCE with the existing public client `straja-web`. A page
  reload gets a new token from the Keycloak session instead of reading one from web storage.
- Roles in the UI only hide buttons. The gateway and the services remain the authority.
- **Two read endpoints** in monitor-service: `GET /api/assets/status` (the whole grid in one request) and
  `GET /api/checks/{id}/latency` (fixed buckets). Without them a 24 h chart would need about 86 pages of results and
  one grid refresh one request per asset, which would exhaust the per-user rate limit.
- **Polling**, not WebSockets: checks run every 10 s at most, so a 10 s refresh loses nothing.
- **Suricata** joins Phase 3 as the network detection source. A Python shipper forwards its `eve.json` alerts, like
  the Cowrie shipper. Wazuh and Security Onion were rejected: they would replace Straja, not feed it.

## Consequences
- Phase 4 shrinks to port baseline, CVE lookup and the intel, honeypot and approval screens.
- Node 24 joins the toolchain (build only; the runtime image is unprivileged nginx).
- A reload needs a live Keycloak session (30 minutes idle).
