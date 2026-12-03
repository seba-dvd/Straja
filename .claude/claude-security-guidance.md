# Security guidance for Straja

- `/internal/**` endpoints are never routed by the gateway; every service validates the JWT itself, not only the gateway.
- Machine clients (services, probe, honeypot shipper) authenticate with Keycloak client credentials; no shared static secrets, no secret defaults that would work in production.
- Scanning and checks run only against assets on the configured allowlist; a target taken from user input must be checked against it first.
- Auto-block honors the never-block allowlist (private ranges, own IPs, gateway/VPN) and every block has a TTL.
- Every state change on incidents and response actions writes an audit event (who, what, when).
- Never log secrets, tokens, full API keys or honeypot credentials at INFO level or above.
- External calls (AbuseIPDB, VirusTotal, NVD, Telegram) go through Resilience4j with timeouts; responses are treated as untrusted input.
