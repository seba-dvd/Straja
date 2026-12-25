# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

**Primary:** a non-expert at home who runs Straja on their own PC. They want to know whether their devices work, whether
anything is attacking them, and what to do next. They may never have used a security tool.

**Secondary:** recruiters and teachers who judge the project in a few minutes. When the two conflict, the home user wins.

Roles in the app: `VIEWER` looks, `ANALYST` also adds devices and handles incidents, `ADMIN` can also delete.

## Product Purpose

Straja (Romanian for "the guard, the watch") answers two questions about a small network: **is it working?** and
**is it safe?** Success means that the home user understands a problem and knows the next step without looking up a term.

It is also a solo portfolio project, so the quality and security of the code count as much as the features.

## Positioning

One self-hosted app answers both questions, and explains every incident in plain words.

## Operating Context

- Runs in Docker on the user's own PC and works only while that PC is on. The dashboard is on `localhost`, or on the
  user's phone through their own private network.
- First use: allow the addresses in `.env`, start Straja, sign in, add a device, choose how to check it.
- Everyday use: a glance at Home, then an incident when something breaks. Checks run every few seconds or minutes.
- The honeypot is optional and needs a rented server. A practice attack shows the same screens without one.
- Guides: `docs/home-setup.md`, `docs/honeypot-setup.md`.

## Capabilities and Constraints

**Works today**
- Devices with ping, TCP, HTTP and TLS checks, status, uptime and response times.
- Incidents that open and close by themselves, with notes, a history and an explanation.
- Attacks page: attackers, passwords, commands and detection rules mapped to MITRE ATT&CK.
- IP lookup with one explained risk score. It needs free keys from the providers.
- Telegram messages. They need a bot token.

**Not built:** automatic blocking, port and vulnerability checks.

**Constraints**
- Straja checks only addresses on an allowlist, which can be changed only in `.env`.
- Buttons are hidden by role, but the server decides what is allowed.
- Text typed by attackers is untrusted and is shown as text only.
- Practice data is always labelled and never mixed with real data.
- Strict Content-Security-Policy; login tokens stay in memory only.

**Terms in the interface:** device (API: asset), incident, solved, attacker, honeypot, practice attack.

**Undecided:** whether the interface stays in English or also gets Romanian; whether devices can be allowed from the
dashboard, which would change a security rule.

## Brand Commitments

- The name **Straja** stays.
- The watchtower logo with its lamp stays (`dashboard/src/components/Logo.tsx`).

## Evidence on Hand

- A practice attack that anyone can play in the app.
- `scripts/dod-phase1.py`, which proves the outage-to-incident loop on the running app.
- Decision records in `docs/adr/`.

There is no real honeypot data, no users, no testimonials and no public demo. Do not invent any.

## Product Principles

1. **Answer first.** Say whether things work and are safe before showing details.
2. **Every problem comes with a next step.** Explain what happened, what it means and what to do.
3. **Never frighten without reason.** Practice, unknown and dangerous must be impossible to confuse.
4. **Be honest about what Straja does not know.** Missing keys, stale data and gaps are shown, not hidden.
5. **Security is not traded for convenience.**

## Accessibility & Inclusion

- WCAG 2.2 AA is the target: full keyboard use, readable contrast, and never colour alone.
- Every screen stays fully usable at phone width.
