# Straja architecture

```
 Browser -> dashboard :5173 (nginx: static files, proxies /api only)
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

 MySQL 8.4: monitor_db, incident_db, intel_db (one user per schema)   Redis: rate limiting, intel cache
```

## The Phase 1 loop
1. monitor-service probes each due check on a virtual thread (TCP, HTTP, TLS expiry) and stores the result.
2. After `failure_threshold` consecutive failures the asset is DOWN; the reconciler signals incident-service (ADR 0003).
3. incident-service opens one incident per `assetId:type` (ADR 0005), writes the audit log and, after commit, sends
   a Telegram alert. Repeats increment `occurrence_count`.
4. When all checks pass again, RECOVERED auto-resolves the incident (audited and alerted).

## Security
- Only the dashboard (5173), the gateway (8080) and Keycloak (8180) publish ports, on 127.0.0.1. Every service validates JWTs itself
  (issuer, audience, expiry, signature; ADR 0002) and checks roles per endpoint.
- `/internal/**` is never routed by the gateway and needs a machine permission inside the service (ADR 0004).
- monitor-service probes only hosts on `MONITOR_ALLOWED_TARGETS`, checked when an asset is saved and before every
  probe; HTTP checks never follow redirects.
- intel-service sends only public IP addresses to its providers, never private ones (ADR 0008).
- Secrets live only in `.env` (gitignored). The Telegram token and the provider keys never reach logs, errors or the database.
- The dashboard keeps tokens in memory only and is served with a strict Content-Security-Policy; roles in the UI only
  hide buttons (ADR 0007).
- Containers: non-root, read-only root filesystem, all capabilities dropped, `no-new-privileges`.
