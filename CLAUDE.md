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
| `dashboard` | 5173 | React + Vite + TypeScript. Its nginx is the one public address, `STRAJA_URL`: the app at `/`, the gateway at `/api`, signing in at `/auth` (ADR 0012). |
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

Maven multi-module monorepo (parent `pom.xml`). Today: `gateway/`, `dashboard/` (React; the public demo is in `dashboard/demo/`), `monitor-service/`, `intel-service/`, `incident-service/`, `common/` (shared DTOs and security config, only if genuinely shared), `infra/` (Compose files, demo targets, Keycloak realm, MySQL setup and backup), `docs/` (`architecture.md`, ADRs in `docs/adr/`, `roadmap.md`), `postman/`, `scripts/` (backup, restore, checks of the running stack), `backups/` (made by Straja, never in git), `.github/workflows/`.

Also `agents/honeypot-shipper/` (Python) and `rules/` (detection YAML). Created in their phase, not before: `agents/probe/` (Python), `infra/grafana/`, `docs/threat-model.md`. The full target tree is in `docs/roadmap.md`.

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

## 6. Data model

The source of truth is the Flyway migrations of each service (`<service>/src/main/resources/db/migration/`). The initial design of `monitor_db`, `intel_db` and `incident_db`, including tables planned for later phases, is in `docs/roadmap.md`.

---

## 7. Phases

Each phase ends in a working, demoable state. **Never start the next phase before the current one meets its Definition of Done.** The scope and Definition of Done of every phase are in `docs/roadmap.md`; read it before planning work that may belong to a later phase.

- **Phase 1 — Core MVP: monitoring + incidents:** done except the real Telegram message (see section 8).
- **Later:** Phase 3 — detection rules + automated response; Phase 4 — dashboard + vulnerability insight; Phase 5 — hardening, deploy, showcase.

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

---

## 8. Current status

- **Current phase:** Phase 1 — **done**, except the real Telegram message (DoD step 2 needs a bot token in `.env`). Phase 2: everything is built and tested with made-up events; its DoD (real honeypot events) still needs a cloud VM and provider keys.
- **Versions (verified 2026-10-14):** Spring Boot 4.1.1, Spring Cloud 2025.1.3, Keycloak 26.8.1, springdoc 3.1.1, Testcontainers 2.0.5, WireMock 3.13.2, Maven 3.9.16 via wrapper.
- **Done:** common (JWT validation, role/permission mapping, ProblemDetail), monitor-service (CRUD, allowlist, TCP/HTTP/TLS checks on virtual threads, status, uptime, DOWN/RECOVERED signaling via client credentials), incident-service (dedup as a DB guarantee, lifecycle, audit log, Telegram alerts with Resilience4j), intel-service IP reputation (AbuseIPDB, VirusTotal, GeoLite, risk score, Redis cache), gateway (routes, JWT, roles, Redis rate limit, `/internal/**` blocked, aggregated Swagger with PKCE login), Dockerfile + full Compose + demo targets, dashboard (ADR 0007: React, in-memory tokens, status grid, latency charts, incident triage), `GET /api/assets/status`, `GET /api/checks/{id}/latency`, CI workflow, Postman collection, ADRs 0001-0008, README, `docs/home-setup.md`.
- **Verified 2026-11-13:** `./mvnw verify` green (95 tests: 58 unit, 37 integration). Full stack healthy in Compose. `python scripts/dod-phase1.py` passed: incident opened 43 s after `docker stop demo-nginx`, auto-resolved 12 s after start, audit log OPENED → AUTO_RESOLVED, security checks 401/404/403/422. Alerts were `SKIPPED` (no Telegram token yet).
- **Verified 2026-12-23** (branch `feat/dashboard`): `./mvnw verify` green (97 tests: 58 unit, 39 integration), 24 dashboard tests, full Compose stack healthy with the dashboard, `scripts/dod-phase1.py` passed (incident after 38 s, auto-resolved after 17 s). Dashboard checked in a browser on the real stack: login, asset page, and a live outage (notice on open and on recovery). Forms and incident actions were only checked by tests with a mocked API.
- **Verified 2026-12-24** (branch `feat/threat-intel`): `./mvnw verify` green (154 tests: 108 unit, 46 integration), 33 dashboard tests, Compose stack healthy, `scripts/dod-phase1.py` passed (incident after 33 s, auto-resolved after 18 s). intel-service has IP reputation (ADR 0008); the dashboard has an IP lookup page, plain-language wording and one-step device adding. Lookups were only tested against WireMock: no provider key is set yet. `start-straja.cmd` was written but never run.
- **Verified 2026-12-24** (branch `feat/attacks`): all Java, dashboard (38) and shipper (16) tests green, Compose stack healthy, `scripts/dod-phase1.py` passed (incident after 38 s, auto-resolved after 17 s). New: ping check (ADR 0009), attack ingest, six detection rules in `rules/`, background lookups, Attacks page with practice attack (ADR 0010), `agents/honeypot-shipper/`, `docs/honeypot-setup.md`, incidents close when their device is deleted (ADR 0003). The practice attack was played and removed in the browser. In a separate test copy the shipper delivered a made-up Cowrie log, survived an outage and sent nothing twice.
- **Design 2026-12-24:** night-watch colors and the watchtower scene on Home and the sign-in page (ADR 0011); product facts for design work are in `PRODUCT.md`. Checked in a browser with made-up data, both themes and phone width.
- **Known gaps:** real Cowrie, cloud VM and Tailscale steps never run; a ping check was never added through the dashboard on the real stack; root `.env.example` lacks the optional keys (provider keys, `HONEYPOT_CLIENT_SECRET`, `INCIDENT_CLIENT_SECRET`); no `block` actions (Phase 3); Telegram not proven with a real bot; a failed backup sends no message; no mTLS (Phase 5); Straja never opened on a real phone or through Tailscale; TLS_EXPIRING signals exist in incident-service but monitor does not send them yet.
- **Verified 2026-12-25** (branch `feat/public-url`, issue 8, ADR 0012): all Java (196), dashboard and shipper tests green. `scripts/check-address.py` passed at the default address, another HTTP address and an HTTPS address behind a proxy that forwards like Tailscale; `scripts/dod-phase1.py` passed on the default setup. In a browser: moving from the wrong address, sign-in, 8 hours signed in, sign-out.
- **Verified 2026-12-25** (branch `fix/keycloak-storage`, issue 9, ADR 0013): 50 dashboard tests green. In a second copy: a changed password survived a new Keycloak container; a changed address and a changed machine secret took effect on saved data; everything recovered after a simulated PC restart with MySQL starting last. The copy in daily use was upgraded in place with the same devices, incidents and audit log, then `scripts/check-address.py` and `scripts/dod-phase1.py` passed.
- **Verified 2026-12-25** (branch `feat/backup-restore`, issue 10, ADR 0014): `scripts/check-backup.py` passed with the copy in daily use as the source (7 devices, 46 incidents, 867 audit entries). In a second copy: damaged, cut-off and foreign files are refused, a backup that breaks halfway puts back what was there, and an `.env` that does not belong to the backup is explained. CI now starts the whole app and runs `check-address.py`, `dod-phase1.py` and `check-backup.py`. Not tried: a real move to another computer, and `BACKUP_DIR` on another disk.
- **Verified 2026-12-25** (branch `feat/public-demo`, issue 7, ADR 0015): the public demo, a separate build of the dashboard with a made-up server inside the page (`npm run dev:demo`). 64 dashboard tests green, both builds and the dashboard image work, and the image has no demo code. In a browser, on desktop and phone width: an outage from unplugging to the closed incident, the practice attack, a reload on an inner page; the page can connect to nothing. Not tried: the published page, because GitHub Pages is not turned on yet (Settings > Pages > Source: GitHub Actions). When an endpoint, a type or a rule of a service changes, `dashboard/demo/` has to follow.
- **Plan approved 2026-12-25** (`docs/deployment-plan.md`): Straja runs on this PC first and moves to an own server later. License: AGPL 3.0. **Approved exception to the phase order:** issues 8 (one address), 9 (Keycloak storage, production mode), 10 (backup), 7 (public demo) and the first release (14 to 21) come before Phases 3 and 4.
- **GitHub since 2026-12-24:** one issue per planned task, grouped by milestones, most with a linked branch. The milestone "Online service (optional)" waits for its first issue, the decision whether to build it at all. `main` accepts only pull requests with the four green checks (not tested with a real push).
- **Next:** issue 5 (the user pastes the lines, Claude may not open `.env` files); publish the demo (issue 7); home test with own devices and the Telegram token, then Straja on the phone (`docs/home-setup.md`); provider keys and a cloud VM for the honeypot (`docs/honeypot-setup.md`) finish Phase 2.
- **Notes:** existing installations never read `straja-realm.json` again, so a new client, role or realm setting also needs a line in `infra/keycloak/apply-settings.sh` (ADR 0013). Run a second copy of the stack only with `docker compose -p <name>` and other ports; the network follows the project name. Run tests with `TESTCONTAINERS_RYUK_DISABLED=true ./mvnw verify` on this machine (Ryuk once killed containers mid-run). Machine permission = `straja-api` client role `incident.signals` → `PERM_incident.signals` (ADR 0004).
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
