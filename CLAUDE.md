# Straja — self-hosted mini-SOC

> *Straja* (Romanian: "the guard / the watch").
> Network monitoring + threat intelligence + honeypot + automated response, built as Spring Boot microservices.

Solo portfolio project. Goal: a realistic, well-engineered security platform that runs on real data and demonstrates
backend, distributed systems, DevSecOps and SOC skills. Quality and security of the code matter as much as features.

---

## 1. What Straja does

Answers two questions about a small network:
- **Is it working?** — uptime, latency, open ports, TLS expiry of my own assets.
- **Is it safe?** — honeypot attack data, threat-intel enrichment, detection rules mapped to MITRE ATT&CK,
  automated response (temporary IP blocks), vulnerability lookup for my own services.

Loop: **detect → enrich → decide → respond → audit**.

---

## 2. Architecture

```
Browser (React dashboard) / Postman
            │
     ┌──────▼──────┐        ┌───────────┐
     │   gateway   │◄──────►│ Keycloak  │  OIDC, roles, client credentials
     └──┬───┬───┬──┘        └───────────┘
        │   │   │
 ┌──────▼┐ ┌▼──────────┐ ┌▼─────────────┐
 │monitor│ │  intel    │ │  incident    │
 │service│►│  service  │◄│  service     │──► Telegram / email
 └───▲───┘ └────┬──────┘ └──▲───────────┘
     │          │           │
     │     AbuseIPDB,       │ events
     │     VirusTotal,      │
     │     GeoLite2, NVD    │
 ┌───┴──────────────┐  ┌────┴─────────────────┐
 │ probe (Python)   │  │ honeypot shipper     │
 │ on Raspberry Pi  │  │ (Cowrie on cloud VM) │
 └──────────────────┘  └──────────────────────┘
```

| Component | Port | Responsibility |
|---|---|---|
| `gateway` | 8080 | Spring Cloud Gateway. Single public entry. JWT validation, role checks, rate limiting (Redis). Never exposes `/internal/**`. |
| `monitor-service` | 8081 | Assets, checks (TCP, HTTP, TLS expiry), scheduler, results, uptime/SLA, port baseline. Accepts results from the probe. |
| `intel-service` | 8082 | IP/domain reputation from pluggable providers, unified risk score 0–100, Redis cache, CVE lookup (NVD). |
| `incident-service` | 8083 | Security events ingestion, detection rules engine, incidents (dedup + lifecycle), audit log, alerts, response actions. |
| `probe` | — | Python agent on Raspberry Pi: local checks, tails auth logs, executes approved block actions with nftables. **Pull model**: polls the API, never accepts inbound connections. |
| `honeypot-shipper` | — | Python script next to Cowrie on an isolated cloud VM; ships `cowrie.json` events to incident-service. |
| `dashboard` | 5173 | React + Vite + TypeScript. |
| Infra | — | MySQL 8 (one schema per service), Redis, Keycloak, later Prometheus + Grafana. |

### Service-to-service communication
- Internal REST endpoints live under `/internal/**`. They are reachable only on the Docker network, never routed by the gateway.
- Every service validates JWTs itself (defense in depth), not only the gateway.
- Machine clients (services, probe, shipper) authenticate with **Keycloak client credentials**. No shared static secrets.
- Monitor → Incident: `POST /internal/incidents/signals` (DOWN / RECOVERED / NEW_OPEN_PORT / TLS_EXPIRING).
- Incident → Intel: `GET /internal/intel/ip/{ip}` for enrichment.

---

## 3. Tech stack

- **Backend:** Java 21, Spring Boot + Spring Cloud. Use the latest stable versions that are compatible with each other. Verify them, don't guess.
- **Build:** Maven multi-module monorepo with a parent POM.
- **Persistence:** Spring Data JPA, MySQL 8, Flyway migrations (one schema per service: `monitor_db`, `intel_db`, `incident_db`).
- **Cache / rate limiting:** Redis.
- **Auth:** Keycloak (realm import JSON in `infra/keycloak/`). Realm roles: `ADMIN`, `ANALYST`, `VIEWER`.
- **Resilience:** Resilience4j (circuit breaker, retry, rate limiter) for all external API calls.
- **Concurrency:** virtual threads for the check scheduler.
- **API docs:** springdoc-openapi (Swagger UI per service).
- **Tests:** JUnit 5, Testcontainers (MySQL, Redis), WireMock for external APIs.
- **Agents:** Python 3.11+ (probe, honeypot shipper), with type hints, pytest and a systemd unit for the probe.
- **Frontend:** React + Vite + TypeScript, OIDC login via Keycloak (PKCE), charts, Leaflet for the attack map.
- **DevOps:** Docker (multi-stage builds, non-root user), Docker Compose, GitHub Actions.
- **Later:** Prometheus, Grafana, Trivy, Syft/CycloneDX SBOM, OWASP Dependency-Check, OWASP ZAP baseline, Caddy for HTTPS.

---

## 4. Repository layout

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
│   ├── mysql/init/
│   └── grafana/
├── docs/
│   ├── architecture.md
│   ├── threat-model.md
│   └── adr/                     # architecture decision records
├── postman/
└── .github/workflows/
```

---

## 5. Conventions

### Code
- Package root: `com.straja.<service>`. Layers: `api` (controllers, DTOs) → `service` → `domain` → `repository`.
- DTOs are Java `record`s. Never expose JPA entities in the API.
- Validate every input with Bean Validation. Use a global `@ControllerAdvice` that returns RFC 7807 `ProblemDetail`.
- Timestamps are UTC `Instant`. Enums are stored as strings.
- Configuration goes through `@ConfigurationProperties`, with no magic values in code.
- Logging is structured (JSON in Docker). Never log secrets, tokens or full API keys.

### API
- Public endpoints go under `/api/<resource>`, internal ones under `/internal/<resource>`.
- Use pagination on every list endpoint.
- Keep OpenAPI annotations good enough for Swagger UI to be the reference.

### Database
- Schema changes go only through Flyway (`V1__init.sql`, ...). `ddl-auto` is `validate`.
- Each service owns its schema. No cross-schema joins or foreign keys.

### Testing
- Unit tests for domain logic: dedup, risk scoring, rules engine.
- Integration tests with Testcontainers for repositories and controllers.
- External APIs are always mocked with WireMock in tests. Tests never hit the internet.

### Git
- Use Conventional Commits (`feat(monitor): ...`, `fix(incident): ...`, `chore(ci): ...`).
- Keep commits small. Every commit compiles and passes tests.

### Security rules (non-negotiable)
- **No secrets in the repo.** Use `.env` (gitignored) plus `.env.example` with placeholders.
- Containers run as a non-root user, with minimal images and only the ports that are needed exposed.
- **Only scan or check assets I own or explicitly control.** Scanning targets must be on an allowlist in config. Never scan arbitrary IPs.
- The honeypot runs only on an **isolated cloud VM**, never on the home network.
- Auto-block has a hard **never-block allowlist** (private ranges, my own IPs, the gateway/VPN) and every block has a TTL.
- Every state change on incidents and response actions writes an audit event (who, what, when).

---

## 6. Data model (initial)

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

---

## 7. Phases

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
- **Rules engine** in incident-service:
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
- **React dashboard:**
  - Keycloak login and an asset status grid with latency charts.
  - An incident list with ack/resolve/comment, and an approval queue for response actions.
  - An intel lookup page and a honeypot page with an attack map and top-N stats.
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

---

## 8. Current status

- **Current phase:** Phase 1 — **done**, except the real Telegram message (DoD step 2 needs a bot token in `.env`). Phase 2 not started.
- **Versions (verified 2026-10-14):** Spring Boot 4.1.1, Spring Cloud 2025.1.3, Keycloak 26.8.1, springdoc 3.1.1, Testcontainers 2.0.5, WireMock 3.13.2, Maven 3.9.16 via wrapper.
- **Done:** common (JWT validation, role/permission mapping, ProblemDetail), monitor-service (CRUD, allowlist, TCP/HTTP/TLS checks on virtual threads, status, uptime, DOWN/RECOVERED signaling via client credentials), incident-service (dedup as a DB guarantee, lifecycle, audit log, Telegram alerts with Resilience4j), intel-service skeleton, gateway (routes, JWT, roles, Redis rate limit, `/internal/**` blocked, aggregated Swagger with PKCE login), Dockerfile + full Compose + demo targets, CI workflow, Postman collection, ADRs 0001-0006, README.
- **Verified 2026-11-13:** `./mvnw verify` green (95 tests: 58 unit, 37 integration). Full stack healthy in Compose. `python scripts/dod-phase1.py` passed: incident opened 43 s after `docker stop demo-nginx`, auto-resolved 12 s after start, audit log OPENED → AUTO_RESOLVED, security checks 401/404/403/422. Alerts were `SKIPPED` (no Telegram token yet).
- **Known gaps:** Telegram not proven with a real bot; CI workflow not run on GitHub yet (no remote); Keycloak in `start-dev`; no TLS/mTLS (Phase 5); deleting an asset while DOWN leaves its incident open (TODO phase 4); TLS_EXPIRING signals exist in incident-service but monitor does not send them yet.
- **Next:** add `TELEGRAM_BOT_TOKEN`/`TELEGRAM_CHAT_ID` and rerun the DoD script; push to GitHub so CI runs; then Phase 2 (intel providers, honeypot shipper; deploy the honeypot early).
- **Notes:** run tests with `TESTCONTAINERS_RYUK_DISABLED=true ./mvnw verify` on this machine (Ryuk once killed containers mid-run). Machine permission = `straja-api` client role `incident.signals` → `PERM_incident.signals` (ADR 0004).
- **Decisions log:** see `docs/adr/`

*(Keep this section updated at the end of every working session.)*

---

## 9. How to work on this repo (instructions for Claude)

1. **Plan before code.** For any non-trivial task, first propose: the files to create or change, the endpoints, the migrations, and the order of steps. Wait for approval.
2. **Stay in the current phase.** Don't build features from later phases. Leave `TODO(phaseN)` notes instead.
3. **Small, verified steps.** After each step, build and run the tests. Fix failures before continuing, then commit.
4. **Verify, don't assume.** Check dependency versions and library APIs rather than guessing. Run `docker compose up` to confirm things actually work.
5. **Ask when ambiguous.** If a requirement here is unclear or conflicts with something, ask instead of inventing.
6. **Respect the security rules in section 5**, especially no secrets in git and scanning only allowlisted own assets.
7. **Record decisions.** Any notable design choice gets a short ADR in `docs/adr/`.
8. **End of session:** update section 8 (Current status) and summarize what changed, how to run it, and what's next.
