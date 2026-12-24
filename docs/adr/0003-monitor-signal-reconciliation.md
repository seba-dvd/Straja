# ADR 0003: Monitor signaling by reconciliation

- **Status:** accepted
- **Date:** 2026-11-13

## Context
monitor-service must tell incident-service when an asset goes DOWN and when it recovers, survive restarts and outages
of incident-service, and neither lose nor spam signals.

## Decision
- Check state (current status, consecutive failures, next run) is stored on `checks`; an asset is DOWN when one of
  its enabled checks has reached its `failure_threshold`.
- `asset_signal_state` stores the last status incident-service **confirmed**. Every tick a reconciler compares both
  and sends the difference: DOWN (repeated every `repeat-interval` while it lasts) or RECOVERED.
- The stored state changes only after a 2xx response: at-least-once delivery without an outbox table;
  incident-service deduplicates.
- Deleting an asset leaves a row in `deleted_assets`, in the same transaction. The reconciler sends RECOVERED for it and
  removes the row once delivered, so its open incident is closed (added 2026-12-24).

## Consequences
- A crash between "sent" and "stored" causes one duplicate signal, which dedup absorbs.
- These columns and the table go beyond the initial data model in CLAUDE.md section 6.
- A single scheduler instance is assumed; scaling monitor-service out needs row leases (TODO phase 5).
