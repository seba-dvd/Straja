# Straja — roadmap and initial data model

Moved out of `CLAUDE.md` on 2026-12-03 so it loads only when needed. `CLAUDE.md` keeps the current phase; this file keeps the full plan.

## Target repository layout

```
straja/
├── CLAUDE.md
├── README.md
├── pom.xml                      # parent
├── gateway/
├── monitor-service/
├── intel-service/
├── incident-service/
├── common/                      # shared DTOs / security config only if genuinely shared
├── agents/
│   ├── probe/
│   └── honeypot-shipper/
├── dashboard/
├── rules/                       # detection rules (YAML)
├── infra/
│   ├── docker-compose.yml
│   ├── docker-compose.demo.yml  # demo targets (nginx, ssh container, ...)
│   ├── keycloak/
│   ├── mysql/                   # creates the databases, daily backup
│   └── grafana/
├── docs/
│   ├── architecture.md
│   ├── threat-model.md
│   └── adr/                     # architecture decision records
├── postman/
└── .github/workflows/
```

## Initial data model

**monitor_db**
- `assets(id, name, host, type[ROUTER|SERVER|WEBSITE|IOT|VM], criticality[LOW|MEDIUM|HIGH], location[CLOUD|HOME], enabled, created_at)`
- `checks(id, asset_id, type[TCP|HTTP|TLS_EXPIRY], port, path, interval_seconds, timeout_ms, failure_threshold, enabled)`
- `check_results(id, check_id, status[UP|DOWN|DEGRADED], latency_ms, message, checked_at)`
- `port_baseline(id, asset_id, port, protocol, approved_at)` *(phase 4)*

**incident_db**
- `security_events(id, source[HONEYPOT|PROBE|MONITOR], event_type, src_ip, username, password, command, asset_id, raw_json, occurred_at)`
- `incidents(id, asset_id, source, type, severity[INFO|LOW|MEDIUM|HIGH|CRITICAL], status[OPEN|ACKNOWLEDGED|RESOLVED], title, dedup_key, mitre_technique, occurrence_count, opened_at, last_seen_at, acked_at, resolved_at)`
- `incident_events(id, incident_id, actor, action, comment, created_at)` (the audit log)
- `alerts(id, incident_id, channel[TELEGRAM|EMAIL], status, sent_at)`
- `response_actions(id, incident_id, type[BLOCK_IP], target, ttl_seconds, status[PENDING_APPROVAL|APPROVED|EXECUTED|EXPIRED|FAILED|REJECTED], requested_at, decided_by, executed_at)` *(phase 3)*

**intel_db**
- `threat_lookups(id, indicator, indicator_type[IP|DOMAIN], risk_score, country, asn, sources_json, checked_at, expires_at)`
- `cve_matches(id, asset_id, service, version, cve_id, cvss, checked_at)` *(phase 4)*

## Phases

Each phase ends in a working, demoable state. **Never start the next phase before the current one meets its Definition of Done.**

### Phase 1 — Core MVP: monitoring + incidents
- Monorepo skeleton, parent POM, Docker Compose (MySQL, Redis, Keycloak, 3 services + gateway), `.env.example`.
- Keycloak realm import: roles `ADMIN`, `ANALYST`, `VIEWER`, dev test users, and client-credentials clients for the services.
- **gateway:** routes, JWT validation, role-based access, Redis rate limiting.
- **monitor-service:**
  - CRUD for assets and checks.
  - Scheduled TCP, HTTP and TLS-expiry checks on virtual threads.
  - Stores results and computes uptime % per asset.
  - After `failure_threshold` consecutive failures, it signals DOWN to incident-service; on recovery it signals RECOVERED.
- **incident-service:**
  - Signals endpoint with **dedup**: one open incident per `assetId:type`, repeats increment `occurrence_count`.
  - Lifecycle: ack and resolve, auto-resolve on recovery.
  - Audit log and Telegram alerts.
- `docker-compose.demo.yml` with demo targets (an nginx container and an SSH container).
- Swagger UI per service, Postman collection, tests, GitHub Actions running build + tests.
- **Definition of done:**
  1. `docker compose up`, then log in as analyst and add the demo nginx container as an asset through the gateway.
  2. Stop the container. Within about 1 minute there is one open incident and one Telegram message.
  3. Start it again. The incident auto-resolves and the audit log shows the whole history.

### Phase 2 — Threat intel + honeypot data
- **intel-service:**
  - A provider interface with AbuseIPDB, VirusTotal and GeoLite2 implementations.
  - A weighted risk score from 0 to 100, with explainable per-source contributions.
  - Redis cache with a 24 h TTL, plus a Resilience4j circuit breaker and retry for each provider.
- **Honeypot:**
  - Cowrie in Docker on a separate cloud VM.
  - `honeypot-shipper` tails `cowrie.json` and sends batched events to `POST /api/ingest/events`, authenticated with client credentials.
- **incident-service:**
  - Stores the security events and enriches source IPs through intel-service.
  - Stats endpoints: top IPs, countries, usernames, passwords, commands, and a timeline.
- **Tip:** deploy the honeypot as early as possible (even during Phase 1) so data accumulates.
- **Definition of done:** real honeypot events visible via the API, each enriched with country and risk score, and intel lookups cached.

### Phase 3 — Detection rules + automated response
- **Suricata** as the network detection source; a Python shipper forwards its `eve.json` alerts (ADR 0007).
- **Rules engine** in incident-service (detection was built early, with Phase 2: ADR 0010; `block` actions are open):
  - YAML rules in `rules/`, loaded at startup and hot-reloadable.
  - Two rule types: single-event match, and threshold (count ≥ N grouped by a field within a time window).
  - Each rule has: `id`, `title`, `mitre` (e.g. `T1110`), `severity`, `condition`, `actions[enrich|notify|block]`.
  - Starter rules: SSH brute force (T1110), credential stuffing, a known-malicious IP (risk ≥ 75), an exposed new service (T1046).
- **Probe** (Python, Raspberry Pi, systemd):
  - Runs local checks for HOME assets and posts the results.
  - Tails `auth.log`/journald for sshd failures and sends them as events.
  - Polls for APPROVED block actions and applies them with an `nftables` set with a timeout, then reports the result.
- **Response:**
  - A rule with a `block` action creates a `response_action`.
  - It is PENDING_APPROVAL by default, or auto-approved when the rule says so and the target is not allowlisted.
  - The TTL expires automatically and everything is audited.
- **Definition of done:** a simulated SSH brute force against the Pi creates a T1110 incident, a Telegram alert, and a block that is applied and then expires.

### Phase 4 — Dashboard + vulnerability insight
- **React dashboard:** the core (login, status grid, latency, incident triage) was built early, on 2026-12-23
  (ADR 0007). Later phases add their screens: intel lookup and honeypot attack map (2), approval queue (3).
- **Port baseline:** the probe runs `nmap -sV` on allowlisted own assets only. A port not in the baseline creates a NEW_OPEN_PORT incident (T1046).
- **CVE lookup:** intel-service maps detected service and version to CVEs via the NVD API (best effort, cached) and shows per-asset risk.
- **Definition of done:** the whole demo can be run from the dashboard, with no Postman needed.

### Phase 5 — Hardening, deploy, showcase
- `docs/threat-model.md`: a STRIDE analysis of Straja itself, with the mitigations implemented.
- mTLS (or at least strict network isolation plus client credentials) between services, Docker secrets, read-only filesystems where possible.
- CI pipeline: build → test → Trivy image scan → SBOM → OWASP Dependency-Check → ZAP baseline against the gateway → push images.
- Prometheus metrics and a Grafana dashboard for Straja's own health.
- Cloud deploy (VM + Docker Compose + Caddy for HTTPS), with a public demo using read-only VIEWER access.
- A README with an architecture diagram, screenshots, CI badges, **real honeypot stats**, "run it in one command", and a 2-minute demo video.
- **Definition of done:** a public HTTPS demo link, a green CI with security scans, and a README that a recruiter understands in 60 seconds.
