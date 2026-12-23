# Straja

*Straja* (Romanian: "the guard / the watch") is a self-hosted mini-SOC: network monitoring, threat intelligence,
a honeypot and automated response, built as Spring Boot microservices.

**Status: Phase 1 done** (monitoring + incidents), with a web dashboard. See [docs/architecture.md](docs/architecture.md) and the
decision records in [docs/adr/](docs/adr/).

| Service | What it does in Phase 1 |
|---|---|
| gateway | Single entry (8080): routing, JWT validation, role checks, Redis rate limiting, Swagger UI |
| monitor-service | Assets and TCP/HTTP/TLS checks on virtual threads, results, status, uptime, DOWN/RECOVERED signals |
| incident-service | Incidents with dedup and lifecycle, audit log, Telegram alerts |
| intel-service | Secured skeleton (threat intel comes in Phase 2) |
| dashboard | React app (5173): status, latency and uptime, incident triage, live updates |

Stack: Java 21, Spring Boot 4.1, Spring Cloud 2025.1, Keycloak 26, MySQL 8.4, Redis 8, Resilience4j,
React 19, TypeScript, Testcontainers, WireMock, Docker Compose, GitHub Actions.

## Run it

Requires Docker (and Java 21 to build and test outside Docker).

```bash
cp .env.example .env        # then replace every change-me value
docker compose -f infra/docker-compose.yml -f infra/docker-compose.demo.yml --env-file .env up -d --build
```

- **Dashboard: <http://localhost:5173>.** Log in as `viewer`, `analyst` or `admin` (passwords from `.env`).
- Swagger UI: <http://localhost:8080/swagger-ui.html>. Click **Authorize** and log in as `analyst`
  (password from `.env`).
- Postman: import `postman/straja.postman_collection.json` and `postman/straja-local.postman_environment.json`, then
  "Get New Access Token" on the collection (authorization code + PKCE).
- Telegram alerts: set `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHAT_ID` in `.env`. Without them alerts are stored as
  `SKIPPED` and logged.

## Demo (Phase 1 Definition of Done)

```bash
python scripts/dod-phase1.py
```

Logs in as analyst, adds the demo nginx through the gateway, stops it (one incident within about a minute), starts it
again (the incident auto-resolves), prints the audit log, then checks the gateway's security rules.

To see the same thing in the dashboard: add `demo-nginx` (HTTP check, port 8080, every 10 s), run
`docker stop demo-nginx`, watch the incident open, then `docker start demo-nginx`.

## Work on the dashboard

Needs Node 24 and the stack above. The dev server uses the same port as the container, so stop that first.

```bash
docker compose -f infra/docker-compose.yml --env-file .env stop dashboard
cd dashboard && npm ci && npm run dev
```

## Build and test

```bash
./mvnw verify
cd dashboard && npm run lint && npm test && npm run build
```

Unit tests plus integration tests with Testcontainers (MySQL, Redis) and WireMock (Keycloak, Telegram,
service-to-service). Tests never reach the internet.
