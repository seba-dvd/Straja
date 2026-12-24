# ADR 0010: Attack events, detection rules and practice runs

- **Status:** accepted
- **Date:** 2026-12-24

## Context
Honeypot events come in bursts, the sender resends after an outage, and every text in them is chosen by an attacker.
The rules engine belongs to Phase 3 in the roadmap, but events without judgement are only a list, so its detection half
was built together with the ingest. Blocking was not.

## Decision
- **Ingest:** `POST /api/ingest/events` takes up to 500 events and needs the machine permission `events.ingest`, which no
  user has. The server sets the source, so a sender cannot pass off honeypot data as something else.
- **No duplicates:** each event has a key (the hash of its log line) that is unique per source, so a batch can be sent
  again.
- **All or nothing:** events, the rules' verdict and the incidents they open share one transaction. Lost races are
  retried, as in ADR 0005.
- **Attacker text** is cut, never rejected, so one absurd password cannot block a batch. It is never logged, and the
  dashboard shows it as text only.
- **Rules** are YAML files in `rules/`, read again every 30 seconds. The parser refuses unknown fields. One broken file
  keeps the last good set in use and shows the problem in the dashboard.
- **One open incident per rule and address.** Further matches are added at most every 5 minutes; after a quiet day the
  incident closes itself. Only rules with `notify: true` send a message.
- **Lookups** run in the background, 3 addresses every 30 seconds, because the free provider quotas are small and a slow
  provider must not hold up the ingest. incident-service uses its own client (`intel.lookup`).
- **Practice runs** use the same pipeline with source `SIMULATION`, addresses from the documentation ranges (RFC 5737)
  and invented countries. They are labelled everywhere and never mixed with real data.
- **Off by default:** without `HONEYPOT_CLIENT_SECRET` and `INCIDENT_CLIENT_SECRET` ingest and lookups are switched off.

## Consequences
- A rule sees one address at a time. Attacks spread over many addresses are not recognised as one.
- A rule judges the latest 5,000 events of an address within its window.
- Events are deleted after 90 days.
- TODO(phase3): block actions with approval, a never-block list and a time limit.
