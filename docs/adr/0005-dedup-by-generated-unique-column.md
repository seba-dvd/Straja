# ADR 0005: Incident dedup as a database guarantee

- **Status:** accepted
- **Date:** 2026-11-13

## Context
"One open incident per `assetId:type`" must hold even when signals race (retries, repeats, multiple instances).

## Decision
- `incidents.open_dedup_key` is a stored generated column: `dedup_key` while the status is not RESOLVED, NULL after.
  A UNIQUE key on it allows any number of resolved incidents but only one unresolved one per key.
- Signals run in READ COMMITTED: the open incident is read with `SELECT ... FOR UPDATE` through that unique index
  (one row locked, no gap locks); a racing "first" signal fails on the unique key, is retried, and deduplicates.

## Consequences
- Verified by an integration test: 12 concurrent DOWN signals produce exactly one incident with occurrence_count 12.
