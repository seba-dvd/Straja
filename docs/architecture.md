# Straja architecture

```
 Browser -> dashboard :5173 (nginx at STRAJA_URL: the app at /, the gateway at /api, signing in at /auth)
            |
            |   Postman / Swagger UI
            |  /
            |  OIDC login (authorization code + PKCE)          +-----------+
            v                                                  | Keycloak  |  realm "straja"
 +---------------------+  JWT validation, roles,               | :8180     |  roles ADMIN/ANALYST/VIEWER
 | gateway :8080       |  Redis rate limit, /internal blocked  +-----------+
 +---------------------+                                             ^  client credentials
    |        |        |                                              |
    v        v        v                                              |
 monitor   incident  intel --> AbuseIPDB,                             |
 :8081     :8083     :8082     VirusTotal,                             |
    |         ^                GeoLite                               |
    +---------+--- POST /internal/incidents/signals -----------------+
    |         |   (monitor-service token, permission incident.signals)
    v         +--> Telegram (alerts, Resilience4j)
 demo targets (allowlisted only)

 MySQL 8.4: monitor_db, incident_db, intel_db, keycloak_db (one user per schema)   Redis: rate limiting, intel cache
```

## Starting
`setup-databases` creates missing schemas and users, then Keycloak starts, then `setup-keycloak` applies the address and the
machine secrets from `.env`. Both run at every start and end by themselves (ADR 0013).

## Backups
`backup` writes all four databases to one file in `backups/` once a day. `scripts/restore.py` brings them back
(ADR 0014).

## The Phase 1 loop
1. monitor-service probes each due check on a virtual thread (ping, TCP, HTTP, TLS expiry) and stores the result.
2. After `failure_threshold` consecutive failures the asset is DOWN; the reconciler signals incident-service (ADR 0003).
3. incident-service opens one incident per `assetId:type` (ADR 0005), writes the audit log and, after commit, sends
   a Telegram alert. Repeats increment `occurrence_count`.
4. When all checks pass again, RECOVERED auto-resolves the incident (audited and alerted).

## The attack loop
1. Cowrie runs on an isolated cloud server. `honeypot-shipper` follows its log and posts batches to
   `POST /api/ingest/events` through the gateway (permission `events.ingest`).
2. incident-service stores what is new and judges it with the rules in `rules/`, in one transaction (ADR 0010).
3. A rule that matches opens one incident per address, mapped to MITRE ATT&CK. Rules with `notify` send a message.
4. In the background new addresses are looked up through `GET /internal/intel/ip/{ip}` (permission `intel.lookup`).
   A high risk score opens an incident too.

A practice run sends made-up events through the same steps, kept apart by their source.

## Security
- Only the dashboard (5173), the gateway (8080) and Keycloak (8180) publish ports, on 127.0.0.1. Every service validates JWTs itself
  (issuer, audience, expiry, signature; ADR 0002) and checks roles per endpoint.
- People use one address, `STRAJA_URL`. It passes on only the parts of Keycloak that signing in needs, never its admin pages
  (ADR 0012).
- `/internal/**` is never routed by the gateway and needs a machine permission inside the service (ADR 0004).
- monitor-service probes only hosts on `MONITOR_ALLOWED_TARGETS`, checked when an asset is saved and before every
  probe; HTTP checks never follow redirects.
- intel-service sends only public IP addresses to its providers, never private ones (ADR 0008).
- The honeypot's client can send events and read nothing. What attackers typed is never logged (ADR 0010).
- Secrets live only in `.env` (gitignored). The Telegram token and the provider keys never reach logs, errors or the database.
  The machine secrets are also in Keycloak's database, so a backup is as private as `.env`.
- The dashboard keeps tokens in memory only and is served with a strict Content-Security-Policy; roles in the UI only
  hide buttons (ADR 0007).
- Containers: non-root, read-only root filesystem, all capabilities dropped, `no-new-privileges`.
