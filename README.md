# Straja

*Straja* (Romanian: "the guard / the watch") is a self-hosted mini-SOC: network monitoring, threat intelligence,
a honeypot and automated response, built as Spring Boot microservices.

**[Try the demo](https://seba-dvd.github.io/Straja/)** in your browser: unplug a device, play an attack. All data is made up, and nothing
leaves the page.

**Status: Phase 1 done** (monitoring + incidents) with a web dashboard; Phase 2 in progress:
IP reputation, attack events and detection rules work; the real honeypot server is still missing. See [docs/architecture.md](docs/architecture.md) and the
decision records in [docs/adr/](docs/adr/).

| Service | What it does |
|---|---|
| gateway | Single entry (8080): routing, JWT validation, role checks, Redis rate limiting, Swagger UI |
| monitor-service | Assets and ping/TCP/HTTP/TLS checks on virtual threads, results, status, uptime, DOWN/RECOVERED signals |
| incident-service | Incidents with dedup and lifecycle, audit log, Telegram alerts, attack events, detection rules (MITRE ATT&CK) |
| intel-service | IP reputation from AbuseIPDB, VirusTotal and GeoLite, one explained risk score, Redis cache |
| dashboard | React app (5173): devices, response times, incident response, attacks, IP lookup, live updates |
| honeypot-shipper | Python agent next to the Cowrie honeypot on a cloud server; sends its events to Straja |

Stack: Java 21, Spring Boot 4.1, Spring Cloud 2025.1, Keycloak 26, MySQL 8.4, Redis 8, Resilience4j,
React 19, TypeScript, Testcontainers, WireMock, Docker Compose, GitHub Actions.

## Run it

Requires Docker (and Java 21 to build and test outside Docker).

```bash
cp .env.example .env        # then replace every change-me value
docker compose -f infra/docker-compose.yml -f infra/docker-compose.demo.yml --env-file .env up -d --build
```

On Windows, `start-straja.cmd` and `stop-straja.cmd` do this with a double-click. To watch your own devices, follow
[docs/home-setup.md](docs/home-setup.md).

- **Dashboard: <http://localhost:5173>.** Log in as `viewer`, `analyst` or `admin` (their first passwords are in `.env`). To open it on
  your phone, see [docs/home-setup.md](docs/home-setup.md#open-it-on-your-phone).
- Swagger UI: <http://localhost:8080/swagger-ui.html>. Click **Authorize** and log in as `analyst`
  (password from `.env`).
- Postman: import `postman/straja.postman_collection.json` and `postman/straja-local.postman_environment.json`, then
  "Get New Access Token" on the collection (authorization code + PKCE).
- Telegram alerts: set `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHAT_ID` in `.env`. Without them alerts are stored as
  `SKIPPED` and logged.
- IP lookup: set any of `ABUSEIPDB_API_KEY`, `VIRUSTOTAL_API_KEY`, or `MAXMIND_ACCOUNT_ID` with `MAXMIND_LICENSE_KEY`
  in `.env` (all free). A source without a key is skipped. Uses GeoLite Data created by MaxMind,
  available from <https://www.maxmind.com>.

- Honeypot: follow [docs/honeypot-setup.md](docs/honeypot-setup.md). To see it work without one, open **Attacks** and
  click **Play a practice attack**.
- Detection rules: one YAML file each in [rules/](rules/), picked up within 30 seconds.
- Backups: one a day in `backups/`. `python scripts/restore.py` brings one back, see
  [docs/home-setup.md](docs/home-setup.md#backups).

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

The public demo needs no stack: `npm run dev:demo`, then <http://localhost:5174/Straja/> (ADR 0015).

## Build and test

```bash
./mvnw verify
cd dashboard && npm run lint && npm test && npm run build && npm run build:demo
cd agents/honeypot-shipper && python -m pytest && python -m mypy   # needs: pip install pytest mypy
```

Against the running stack: `python scripts/check-address.py` signs in and out at the public address, and
`python scripts/check-backup.py` restores a backup into a second, empty copy and compares both.

Unit tests plus integration tests with Testcontainers (MySQL, Redis) and WireMock (Keycloak, Telegram,
intel providers, service-to-service). Tests never reach the internet.
