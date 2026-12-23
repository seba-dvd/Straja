# ADR 0008: IP reputation and its score

- **Status:** accepted
- **Date:** 2026-12-24

## Context
Phase 2 needs one risk score (0-100) per IP address from several providers with small free quotas, and people must be
able to see why an address got its score.

## Decision
- **Sources:** AbuseIPDB (weight 60) and VirusTotal (weight 40) score; MaxMind GeoLite only adds country and network.
  AbuseIPDB's confidence score is used as it is. VirusTotal gives verdict counts, so each malicious verdict is worth
  10 points and each suspicious one 5, up to 100: one engine alone is often a false positive.
- **Score:** the weighted average of the providers that gave a score. A provider that failed or has no key is left out
  instead of counting as 0. If nobody scored, the score is `null` (UNKNOWN), never 0. Levels: LOW, MEDIUM from 25,
  HIGH from 75 (the threshold the Phase 3 rules will use).
- **Quota:** each provider has its own rate limiter, retry and circuit breaker. Complete results stay in Redis for
  24 hours, results with a failed provider for 10 minutes. The cache key names the configured providers, so adding a
  key takes effect at once. Only analysts can look addresses up; viewers read past results.
- **Privacy:** only public address literals are sent. Private, reserved and malformed input is refused with 422, and
  host names are never resolved.
- **GeoLite web service**, not the downloadable database: nothing to store or update, and 1,000 lookups a day are enough.

## Consequences
- Looked-up addresses are shared with the providers.
- An average can hide one strong opinion: 100 from AbuseIPDB and 0 from VirusTotal gives 60. The page therefore shows
  every source.
- `/internal/intel/**` stays closed until incident-service needs it for honeypot events.
