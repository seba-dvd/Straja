# Straja

*Straja* (Romanian: "the guard / the watch") is a self-hosted mini-SOC: network monitoring, threat intelligence,
a honeypot and automated response, built as Spring Boot microservices.

> Work in progress. Phase 1 (monitoring + incidents) is under construction. See `CLAUDE.md` for the full spec.

## Build

Requires Java 21 and Docker (for Testcontainers). Maven is provided by the wrapper.

```bash
./mvnw verify
```
